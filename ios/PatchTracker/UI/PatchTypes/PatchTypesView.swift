import SwiftUI
import SwiftData

/// The patch catalog. Reads the seeded `PatchType`s via `@Query` and renders each with the ported
/// `PatchIcon` system, mirroring the Android `PatchTypesScreen`. The toolbar "+" adds a custom
/// patch type; the per-row pencil edits one — including the seeded catalog's — through the same
/// form. No prices: those live on the league's Google Sheet.
struct PatchTypesView: View {
    @Query(sort: \PatchType.name) private var patchTypes: [PatchType]
    @State private var showingAdd = false
    @State private var editing: PatchType?

    var body: some View {
        List(patchTypes) { type in
            HStack(spacing: 12) {
                PatchTypeIcon(patchType: type, size: 40)
                Text(type.name)
                Spacer()
                Button { editing = type } label: { Image(systemName: "pencil") }
                    .buttonStyle(.borderless)
                    .accessibilityLabel("Edit patch type")
            }
        }
        .navigationTitle("Patch Types")
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button { showingAdd = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("Add patch type")
            }
            ToolbarItem(placement: .primaryAction) {
                HelpAction(title: "Patch Types")
            }
            ToolbarItem(placement: .primaryAction) {
                AboutAction()
            }
        }
        .sheet(isPresented: $showingAdd) { NewPatchTypeView { _ in } }
        .sheet(item: $editing) { type in NewPatchTypeView(existing: type) { _ in } }
    }
}
