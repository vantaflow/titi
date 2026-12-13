package com.titi.tv.ui.pairing

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Matrice d'un QR code : `true` = case noire. Sans marge (l'écran met son propre fond blanc autour). */
fun qrMatrix(text: String): Array<BooleanArray> {
    val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0)
    val bits = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    return Array(bits.height) { y -> BooleanArray(bits.width) { x -> bits[x, y] } }
}

/** Adresse ouverte par le QR code : la page du site avec le code déjà rempli. */
fun pairingUrl(baseUrl: String, code: String) = "$baseUrl/?c=$code"

/** « AB2CD3 » → « AB2 CD3 » : plus facile à lire de loin. */
fun spacedCode(code: String) = if (code.length == 6) "${code.take(3)} ${code.drop(3)}" else code
