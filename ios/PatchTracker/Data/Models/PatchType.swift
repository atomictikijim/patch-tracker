import Foundation
import SwiftData

/// A kind of patch that can be awarded. Built-in APA patches carry an `iconKey` into the
/// SF-Symbol table in `PatchIcon`; custom patches instead carry an `imagePath`. `name` is
/// unique (mirrors the Android `patch_types.name` index) so seeding self-heals without dupes.
@Model
final class PatchType {
    @Attribute(.unique) var name: String
    /// Identifies a built-in icon category for default APA patches (nil for custom patches).
    var iconKey: String?
    /// Short overlay text, e.g. a skill level number or "20-0" (nil when not applicable).
    var badgeText: String?
    /// Filename (relative to the app Documents dir) of a user-captured photo of the physical
    /// patch. Overrides `iconKey` when set. Stored relative — never absolute — because iOS
    /// sandbox paths change across reinstall/migration.
    var imagePath: String?
    /// **Legacy and unused — kept for one release.** This was W2's per-patch price. Prices live on
    /// the league's Google Sheet now (keyed by the date a line was earned), so nothing reads or
    /// writes this any more. It stays declared so an existing iPhone store, which was created with
    /// this attribute, opens with an unchanged schema instead of relying on SwiftData's
    /// attribute-removal migration, which cannot be exercised on this machine and would leave the
    /// app unable to open at all if it went wrong. Remove it in a later release, once a build that
    /// declares it has opened every installation's store once. See `NOTES.md` 2026-12-03.
    var unitCostCents: Int?

    @Relationship(deleteRule: .cascade, inverse: \PatchAwardLine.patchType)
    var lines: [PatchAwardLine] = []

    init(
        name: String,
        iconKey: String? = nil,
        badgeText: String? = nil,
        imagePath: String? = nil
    ) {
        self.name = name
        self.iconKey = iconKey
        self.badgeText = badgeText
        self.imagePath = imagePath
    }
}
