package java.net
internal object Wire_ { class Got(val code: Int, val headers: Map<String, String>, val body: java.io.InputStream); class Call(val url: String, val method: String, val h: Map<String, String>, val b: ByteArray?, val c: Int, val r: Int, val f: Boolean) { fun run(): Got = throw UnknownHostException(url); fun stop() {} } }
