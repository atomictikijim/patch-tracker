import SwiftUI
import SwiftData

/// Add or edit a patch type: its name and an optional camera photo of the physical patch.
/// Mirrors the Android `PatchTypeFormDialog`, which serves both the add and the edit dialog.
/// Camera-only for photos (no "Choose from Device"), matching Android v0.1.8 where the gallery
/// pick is offered on patch awards only.
///
/// Deliberately no price: prices live on the league's Google Sheet, keyed by the date each line
/// was earned, and the app never quotes money.
///
/// Adding: if a patch type with the same name already exists, it's reused rather than duplicated
/// (mirrors `PatchRepository.addPatchType`); the reused type's existing photo is left untouched.
/// Editing (`existing` set) writes name and photo onto that type.
struct NewPatchTypeView: View {
    var existing: PatchType?
    var onCreate: (PatchType) -> Void
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Query private var allPatchTypes: [PatchType]

    @State private var name: String
    @State private var imagePath: String?

    init(existing: PatchType? = nil, onCreate: @escaping (PatchType) -> Void) {
        self.existing = existing
        self.onCreate = onCreate
        _name = State(initialValue: existing?.name ?? "")
        _imagePath = State(initialValue: existing?.imagePath)
    }

    private var trimmedName: String { name.trimmingCharacters(in: .whitespaces) }

    /// True for a seeded built-in APA patch (any type with an `iconKey`).
    private var isSeeded: Bool { existing?.iconKey != nil }

    private var canSave: Bool { !trimmedName.isEmpty }

    /// A seeded (built-in APA) patch keeps its name: `Seeder` re-inserts any missing seed by
    /// name on every launch, so renaming one would make the original name come back as a
    /// duplicate. Its photo stays editable.

    var body: some View {
        NavigationStack {
            Form {
                TextField("Patch Name", text: $name)
                    .disabled(isSeeded)
                Section("Photo") {
                    PhotoField(photoPath: $imagePath, allowsLibraryPick: false, kind: .type)
                }
            }
            .navigationTitle(existing == nil ? "Add Patch Type" : "Edit Patch Type")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { save() }
                        .disabled(!canSave)
                }
            }
        }
    }

    private func save() {
        if let existing {
            // Never rename a seeded type, even if some future caller enables the field.
            if existing.iconKey == nil {
                existing.name = trimmedName
            }
            existing.imagePath = imagePath
            try? context.save()
            onCreate(existing)
        } else if let match = allPatchTypes.first(where: { $0.name.caseInsensitiveCompare(trimmedName) == .orderedSame }) {
            onCreate(match)
        } else {
            let newType = PatchType(name: trimmedName, imagePath: imagePath)
            context.insert(newType)
            try? context.save()
            onCreate(newType)
        }
        dismiss()
    }
}
