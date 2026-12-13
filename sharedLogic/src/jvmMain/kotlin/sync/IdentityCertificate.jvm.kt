package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyPair
import java.security.cert.X509Certificate
import java.util.Date

internal actual fun selfSignedCertificate(pair: KeyPair, serial: BigInteger, notBefore: Date, notAfter: Date): X509Certificate {
    val name = X500Name("CN=tyba")
    val builder = JcaX509v3CertificateBuilder(name, serial, notBefore, notAfter, name, pair.public)
    return JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(pair.private)))
}
