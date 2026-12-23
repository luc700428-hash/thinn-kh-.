import ctypes, os, subprocess, numpy as np
_d = os.path.dirname(os.path.abspath(__file__)); _so = '/tmp/occlude_t3d.so'
if not os.path.exists(_so) or os.path.getmtime(_so) < os.path.getmtime(_d + '/occlude.c'): subprocess.check_call(['gcc', '-O3', '-march=native', '-ffast-math', '-shared', '-fPIC', _d + '/occlude.c', '-o', _so, '-lm'])
_l = ctypes.CDLL(_so)
def ao(P, N, T, reach, rays, ground=False):
    P = np.ascontiguousarray(P, np.float32); N = np.ascontiguousarray(N, np.float32); T = np.ascontiguousarray(T, np.int32); o = np.ones(len(P), np.float32); f = lambda a: a.ctypes.data_as(ctypes.c_void_p); _l.ao(f(P), f(N), len(P), f(T), len(T), ctypes.c_float(reach), rays, int(ground), f(o)); return o
