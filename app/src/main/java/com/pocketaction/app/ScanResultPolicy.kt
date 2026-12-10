package com.pocketaction.app

/**
 * Small deterministic rules shared by the camera scanner and JVM tests.
 * Camera frames and ML Kit tasks remain owned by ScannerActivity.
 */
internal object ScanResultPolicy {
    fun firstUsableBarcode(values: List<String?>): String? =
        values.firstOrNull { !it.isNullOrBlank() }

    fun isUsableText(value: String): Boolean =
        value.isNotBlank() && value.length >= MIN_TEXT_LENGTH

    private const val MIN_TEXT_LENGTH = 4
}
