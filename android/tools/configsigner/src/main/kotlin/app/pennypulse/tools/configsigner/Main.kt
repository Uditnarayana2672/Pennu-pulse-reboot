package app.pennypulse.tools.configsigner

import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ConfigEnvelope
import app.pennypulse.formats.ConfigPayloadParser
import app.pennypulse.formats.ConfigVerifier
import app.pennypulse.formats.FormatJson
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import kotlin.system.exitProcess

private const val USAGE = """configsigner commands:
  keygen --out <dir> [--keyId <id>]   writes <dir>/<keyId>.key (PKCS#8, base64) and prints the public key (X.509, base64)
  sign   --in <source.json> --key <file.key> --keyId <id> --out <signed.json>
  verify --in <signed.json> --pub <base64>"""

fun main(args: Array<String>) {
    try {
        val opts = parse(args.drop(1))
        when (args.firstOrNull()) {
            "keygen" -> keygen(File(opts.need("out")), opts["keyId"])
            "sign" -> sign(File(opts.need("in")), File(opts.need("key")), opts.need("keyId"), File(opts.need("out")))
            "verify" -> verify(File(opts.need("in")), opts.need("pub"))
            else -> fail(USAGE)
        }
    } catch (e: ToolError) {
        fail(e.message ?: "error")
    }
}

class ToolError(message: String) : Exception(message)

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(1)
}

private fun parse(args: List<String>): Map<String, String> {
    val out = mutableMapOf<String, String>()
    var i = 0
    while (i < args.size) {
        val name = args[i]
        if (!name.startsWith("--") || i + 1 >= args.size) throw ToolError("Bad arguments near '$name'\n$USAGE")
        out[name.removePrefix("--")] = args[i + 1]
        i += 2
    }
    return out
}

private fun Map<String, String>.need(name: String) = this[name] ?: throw ToolError("Missing --$name\n$USAGE")

/** True when [file] sits inside a folder tree that has a .git entry: a private key must never go there (P9-C4). */
fun insideGitRepository(file: File): Boolean = generateSequence(file.canonicalFile) { it.parentFile }.any { File(it, ".git").exists() }

fun keygen(outDir: File, keyIdOption: String?) {
    if (insideGitRepository(
            outDir,
        )
    ) {
        throw ToolError("Refusing: ${outDir.canonicalPath} is inside a git repository. Use a folder outside it, e.g. ~/.pennypulse/keys/")
    }
    val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val publicKey = Base64.getEncoder().encodeToString(pair.public.encoded)
    val keyId = keyIdOption ?: ("pp-" + MessageDigest.getInstance("SHA-256").digest(pair.public.encoded).take(4).joinToString("") { "%02x".format(it) })
    require(keyId.matches(Regex("[A-Za-z0-9._-]+"))) { "keyId may use letters, digits, . _ -" }
    outDir.mkdirs()
    val file = File(outDir, "$keyId.key")
    if (file.exists()) throw ToolError("Refusing to overwrite ${file.path}")
    file.writeText(Base64.getEncoder().encodeToString(pair.private.encoded) + "\n")
    runCatching { Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------")) }
    println("keyId:      $keyId")
    println("private:    ${file.path}   (keep outside the repo and in a password manager)")
    println("public key: $publicKey")
}

fun signBytes(payload: ByteArray, privateKeyBase64: String, keyId: String): String {
    val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKeyBase64.trim())))
    val signature = Signature.getInstance(ConfigVerifier.ALGORITHM).run {
        initSign(key)
        update(payload)
        sign()
    }
    val b64 = Base64.getEncoder()
    return FormatJson.encodeToString(ConfigEnvelope.serializer(), ConfigEnvelope(keyId, b64.encodeToString(payload), b64.encodeToString(signature)))
}

fun sign(source: File, keyFile: File, keyId: String, out: File) {
    val bytes = source.readBytes()
    when (val parsed = ConfigPayloadParser.parse(bytes)) {
        is PennyResult.Err -> throw ToolError("Refusing to sign ${source.path}: ${(parsed.error as PennyError.Unexpected).code}")
        is PennyResult.Ok -> println("Signing configVersion ${parsed.value.meta.configVersion} for channel ${parsed.value.meta.channel}")
    }
    out.parentFile?.mkdirs()
    out.writeText(signBytes(bytes, keyFile.readText(), keyId) + "\n")
    println("Wrote ${out.path}")
}

fun verify(signed: File, publicKeyBase64: String) {
    val json = signed.readText()
    val keyId = FormatJson.decodeFromString(ConfigEnvelope.serializer(), json).keyId
    when (val result = ConfigVerifier(mapOf(keyId to publicKeyBase64)).verify(json)) {
        is PennyResult.Ok -> println("OK keyId=$keyId configVersion=${result.value.configVersion} channel=${result.value.payload.meta.channel}")
        is PennyResult.Err -> throw ToolError("INVALID: ${(result.error as PennyError.Unexpected).code}")
    }
}
