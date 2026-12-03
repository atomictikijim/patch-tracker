import SwiftUI
import SwiftData

/// Add or edit a patch type: its name, an optional camera photo of the physical patch, and an
/// optional price per patch. Mirrors the Android `PatchTypeFormDialog`, which serves both the add
/// and the edit dialog. Camera-only for photos (no "Choose from Device"), matching Android
/// v0.1.8 where the gallery pick is offered on patch awards only.
///
/// Adding: if a patch type with the same name already exists, it's reused rather than duplicated
/// (mirrors `PatchRepository.addPatchType`); the reused type's existing photo and price are left
/// untouched. Editing (`existing` set) writes name, photo and price onto that type — the price is
/// what the session cost summary reads.
struct NewPatchTypeView: View {
    var existing: PatchType?
    var onCreate: (PatchType) -> Void
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Query private var allPatchTypes: [PatchType]

    @State private var name: String
    @State private var imagePath: String?
    @State private var priceText: String

    init(existing: PatchType? = nil, onCreate: @escaping (PatchType) -> Void) {
        self.existing = existing
        self.onCreate = onCreate
        _name = State(initialValue: existing?.name ?? "")
        _imagePath = State(initialValue: existing?.imagePath)
        // Pre-filled without the "$": the field is plain dollars and cents (the "$" sits beside
        // it), and `formatCents` always produces two decimals so the round-trip is exact.
        // `existing?.unitCostCents` is a double optional (optional chain onto an optional
        // property), so flatten it before mapping over the cents.
        _priceText = State(initialValue: (existing?.unitCostCents ?? nil)
            .map { formatCents($0).replacingOccurrences(of: "$", with: "") } ?? "")
    }

    private var trimmedName: String { name.trimmingCharacters(in: .whitespaces) }

    /// True for a seeded built-in APA patch (any type with an `iconKey`).
    private var isSeeded: Bool { existing?.iconKey != nil }

    private var canSave: Bool { !trimmedName.isEmpty && isValidPriceText(priceText) }

    /// A seeded (built-in APA) patch keeps its name: `Seeder` re-inserts any missing seed by
    /// name on every launch, so renaming one would make the original name come back as a
    /// duplicate. Its price and photo stay editable.

    var body: some View {
        NavigationStack {
            Form {
                TextField("Patch Name", text: $name)
                    .disabled(isSeeded)
                Section("Photo") {
                    PhotoField(photoPath: $imagePath, allowsLibraryPick: false, kind: .type)
                }
                Section {
                    HStack(spacing: 4) {
                        Text("$").foregroundStyle(.secondary)
                        TextField("Price per patch", text: $priceText)
                            .keyboardType(.decimalPad)
                    }
                    if !isValidPriceText(priceText) {
                        Text("Enter dollars and cents, like 12.50.")
                            .font(.footnote)
                            .foregroundStyle(.red)
                    }
                } header: {
                    Text("Price")
                } footer: {
                    Text("Optional — blank means no price set yet.")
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
        let unitCostCents = parsePriceCents(priceText)
        if let existing {
            // Never rename a seeded type, even if some future caller enables the field.
            if existing.iconKey == nil {
                existing.name = trimmedName
            }
            existing.imagePath = imagePath
            existing.unitCostCents = unitCostCents
            try? context.save()
            onCreate(existing)
        } else if let match = allPatchTypes.first(where: { $0.name.caseInsensitiveCompare(trimmedName) == .orderedSame }) {
            onCreate(match)
        } else {
            let newType = PatchType(name: trimmedName, imagePath: imagePath, unitCostCents: unitCostCents)
            context.insert(newType)
            try? context.save()
            onCreate(newType)
        }
        dismiss()
    }
}
