package space.altavox.data.local

/**
 * Backward-compatible alias preserving existing `PosDatabase` references
 * while backed by the singleton Room `AppDatabase`.
 */
typealias PosDatabase = AppDatabase
