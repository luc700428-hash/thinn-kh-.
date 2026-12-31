import Foundation

/// Ogg Vorbis, which Apple's players do not read: the app's sounds and the game's four part music.
final class Ogg {
    private var open: [Int64: OpaquePointer] = [:]
    private var last: Int64 = 0
    private let lock = NSLock()

    private func file(_ h: Int64) -> OpaquePointer? { lock.lock(); defer { lock.unlock() }; return open[h] }

    func start(_ path: String) -> Int64 {
        var error: Int32 = 0
        guard let f = stb_vorbis_open_filename(path, &error, nil) else { return 0 }
        lock.lock(); defer { lock.unlock() }
        last += 1; open[last] = f; return last
    }
    func channels(_ h: Int64) -> Int32 { file(h).map { Int32(stb_vorbis_get_info($0).channels) } ?? 2 }
    func rate(_ h: Int64) -> Int32 { file(h).map { Int32(stb_vorbis_get_info($0).sample_rate) } ?? 44100 }
    func frames(_ h: Int64) -> Int32 { file(h).map { Int32(clamping: stb_vorbis_stream_length_in_samples($0)) } ?? 0 }
    func read(_ h: Int64, _ address: Int64, _ frames: Int32) -> Int32 {
        guard frames > 0, let f = file(h), let out = UnsafeMutablePointer<Int16>(bitPattern: Int(address)) else { return 0 }
        let n = Int32(stb_vorbis_get_info(f).channels)
        return stb_vorbis_get_samples_short_interleaved(f, n, out, frames * n)
    }
    func rewind(_ h: Int64) { if let f = file(h) { stb_vorbis_seek_start(f) } }
    func close(_ h: Int64) { lock.lock(); let f = open.removeValue(forKey: h); lock.unlock(); if let f { stb_vorbis_close(f) } }
}
