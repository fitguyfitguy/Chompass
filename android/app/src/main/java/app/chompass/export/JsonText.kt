package app.chompass.export

/**
 * Text read from a user-supplied file can start with a byte order mark: Windows editors add
 * one when they save as UTF-8, and both the JSON parser and the CSV sniffers reject it.
 * Every file importer strips it first.
 */
internal fun String.withoutByteOrderMark(): String = removePrefix("\uFEFF")
