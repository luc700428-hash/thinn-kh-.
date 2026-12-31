package java.util.concurrent.locks
class ReentrantLock { private val m = Monitor_(); fun lock() = m.lock(); fun unlock() = m.unlock(); fun tryLock() = m.tryLock() }
