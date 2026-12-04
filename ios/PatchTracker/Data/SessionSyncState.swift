import Foundation

/// Marks a session whose upload succeeded, so an open session with no awards left can still be
/// synced to clear its rows on the sheet.
///
/// It has to be written only **after** the endpoint accepted the upload — never when
/// `session.syncId` is created, which happens before the request goes out — otherwise a failed
/// first attempt would let a rep clear the sheet rows of a session that never reached it. The
/// marker lives beside `PendingSync`'s files and is cleared with the session, the same lifetime
/// as its prepared upload body.
enum SessionSyncState {
    private static func fileURL(sessionId: String) -> URL? {
        guard !sessionId.isEmpty else { return nil }
        let fm = FileManager.default
        guard let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else {
            return nil
        }
        let dir = base.appendingPathComponent("sync_state", isDirectory: true)
        do {
            try fm.createDirectory(at: dir, withIntermediateDirectories: true)
            return dir.appendingPathComponent("\(sessionId).marker")
        } catch {
            return nil
        }
    }

    @discardableResult
    static func markUploaded(sessionId: String) -> Bool {
        guard let url = fileURL(sessionId: sessionId) else { return false }
        return (try? Data().write(to: url, options: .atomic)) != nil
    }

    static func hasUploaded(sessionId: String) -> Bool {
        guard let url = fileURL(sessionId: sessionId) else { return false }
        return FileManager.default.fileExists(atPath: url.path)
    }

    static func clear(sessionId: String) {
        guard let url = fileURL(sessionId: sessionId) else { return }
        try? FileManager.default.removeItem(at: url)
    }
}
