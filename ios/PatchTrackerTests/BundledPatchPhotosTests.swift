import XCTest
@testable import PatchTracker

/// The bundled artwork is keyed by the seeded patch name, which is the only thing tying a store photo
/// to a catalog entry. A seed renamed without its photo (or a typo in the map) would silently drop the
/// patch back to a generic icon, so both directions are pinned here.
final class BundledPatchPhotosTests: XCTestCase {

    func testEveryBundledArtworkBelongsToASeededPatch() {
        let seeds = Set(DefaultPatchTypes.seeds.map(\.name))
        for name in BundledPatchPhotos.byPatchName.keys {
            XCTAssertTrue(seeds.contains(name), "\(name) is not a seeded patch name")
        }
    }

    func testEveryBundledArtworkIsInTheBundle() {
        for (name, resource) in BundledPatchPhotos.byPatchName {
            XCTAssertNotNil(UIImage(named: resource), "\(name) is missing \(resource).png from the bundle")
        }
    }

    func testCustomPatchesGetNoBundledArtwork() {
        XCTAssertNil(BundledPatchPhotos.image(for: "My League Patch"))
    }
}
