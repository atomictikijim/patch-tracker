import Foundation

/// The upload body for a session, written when the session is exported and kept until an upload
/// succeeds — the iOS counterpart of the Android `PendingSync`.
///
/// It has to be persisted rather than rebuilt later: finalizing a session deletes its awarded
/// patch lines (only the still-owed ones carry forward to the current session), so by the time
/// you would want to retry, the rows are gone. The file holds no token — `SyncClient` adds that
/// at send time — so a waiting upload on the device contains nothing secret.
///
/// Files live in Application Support (not Documents) so they are never exposed through the Files
/// app or an iTunes backup UI, and are named by the session's `syncId`, the same value that makes
/// the upload idempotent.
enum PendingSync {
    private static func directory() -> URL? {
        let fm = FileManager.default
        guard let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else {
            return nil
        }
        let dir = base.appendingPathComponent("pending_sync", isDirectory: true)
        do {
            try fm.createDirectory(at: dir, withIntermediateDirectories: true)
            return dir
        } catch {
            return nil
        }
    }

    private static func fileURL(syncId: String) -> URL? {
        guard !syncId.isEmpty else { return nil }
        return directory()?.appendingPathComponent("\(syncId).json")
    }

    @discardableResult
    static func save(_ payload: String, syncId: String) -> Bool {
        guard let url = fileURL(syncId: syncId) else { return false }
        do {
            try Data(payload.utf8).write(to: url, options: .atomic)
            return true
        } catch {
            return false
        }
    }

    static func load(syncId: String) -> String? {
        guard let url = fileURL(syncId: syncId), FileManager.default.fileExists(atPath: url.path) else {
            return nil
        }
        return try? String(contentsOf: url, encoding: .utf8)
    }

    static func exists(syncId: String) -> Bool {
        guard let url = fileURL(syncId: syncId) else { return false }
        return FileManager.default.fileExists(atPath: url.path)
    }

    static func clear(syncId: String) {
        guard let url = fileURL(syncId: syncId) else { return }
        try? FileManager.default.removeItem(at: url)
    }
}
