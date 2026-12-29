// Times TinyTranslate on a phone (#2335). Throwaway: the interface is in Portuguese for the one person who runs it.
import SwiftUI

let samples: [(lang: String, text: String)] = [
    ("en", "After the party of heroes defeated the Demon King, they restored peace to the land and returned to lives of solitude. Generations pass, and the elven mage Frieren comes face to face with humanity's mortality."),
    ("en", "In a world where hunters must battle deadly monsters to protect mankind, Sung Jinwoo, the weakest hunter of them all, finds himself in a never-ending struggle for survival."),
    ("en", "New season streaming Friday. Subscribe and hit the bell so you don't miss it!"),
    ("ja", "魔王を倒した勇者一行の後日譚。エルフの魔法使いフリーレンは、人間の寿命の短さを知り、人を知るための旅に出る。"),
]

/// Short lines as subtitles have them; an episode of 24 minutes has about 360.
let subtitleLines = [
    "Did you hear that?", "It comes from under the pier.", "We should not be here.", "Wait, I think someone followed us.",
    "I told you this was a bad idea.", "Keep your voice down.", "What are you talking about?", "She never said anything about a key.",
    "If we leave now, we can still make the last train.", "You don't understand.", "My father built this place before I was born.",
    "That was a long time ago.", "Then why is the light still on?", "Run!", "I'm not leaving without you.",
    "Tell me the truth, just this once.", "He knew it would end like this.", "Give me a minute.", "Are you sure about that?",
    "Tomorrow, everything changes.",
]

func memoryMB() -> Int {
    var info = task_vm_info_data_t()
    var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<natural_t>.size)
    let result = withUnsafeMutablePointer(to: &info) {
        $0.withMemoryRebound(to: integer_t.self, capacity: Int(count)) { task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count) }
    }
    return result == KERN_SUCCESS ? Int(info.phys_footprint / 1_000_000) : -1
}

final class Engine {
    private var core: OpaquePointer?
    private var translators: [String: OpaquePointer] = [:]

    private func path(_ name: String) -> String { Bundle.main.path(forResource: name, ofType: "ttpack") ?? "" }

    /// The translator into Portuguese from `source`, and the milliseconds it took to load, 0 when it was loaded already.
    func translator(_ source: String) -> (OpaquePointer?, Int, String) {
        if let loaded = translators[source] { return (loaded, 0, "") }
        let start = Date()
        var error = [CChar](repeating: 0, count: 256)
        if core == nil { core = tinytranslate_core_load_file(path("core"), &error, error.count) }
        guard let core else { return (nil, 0, String(cString: error)) }
        let loaded = tinytranslate_load_file(core, path(source), path("\(source)_in"), path("pt"), path("pt_out"), &error, error.count)
        guard let loaded else { return (nil, 0, String(cString: error)) }
        tinytranslate_set_threads(loaded, UInt32(min(4, ProcessInfo.processInfo.activeProcessorCount)))
        translators[source] = loaded
        return (loaded, Int(Date().timeIntervalSince(start) * 1000), "")
    }

    func translate(_ translator: OpaquePointer, _ text: String, beam: UInt32) -> (String, Int) {
        let start = Date()
        var length = 0
        let out = tinytranslate_translate(translator, text, 0, 0, beam, 0, &length)
        defer { tinytranslate_string_free(out) }
        return (out.map { String(cString: $0) } ?? "(sem resposta)", Int(Date().timeIntervalSince(start) * 1000))
    }
}

@MainActor
final class Model: ObservableObject {
    @Published var report = ""
    @Published var running = false
    private let engine = Engine()

    func measure(_ texts: [(lang: String, text: String)]) {
        running = true
        report = "\(UIDevice.current.systemName) \(UIDevice.current.systemVersion)\n"
        let engine = engine
        Task.detached(priority: .userInitiated) {
            for sample in texts {
                let (translator, loadMs, error) = engine.translator(sample.lang)
                guard let translator else {
                    await self.add("Falhou ao carregar \(sample.lang): \(error)\n")
                    continue
                }
                if loadMs > 0 { await self.add("Carregar \(sample.lang)→pt: \(loadMs) ms\n") }
                await self.add("\n[\(sample.lang), \(sample.text.count) letras]\n\(sample.text)\n")
                for beam: UInt32 in [1, 4] {
                    let (out, ms) = engine.translate(translator, sample.text, beam: beam)
                    await self.add("\n\(beam == 1 ? "Rápido" : "Melhor"): \(ms) ms, \(memoryMB()) MB\n\(out)\n")
                }
            }
            await self.done()
        }
    }

    /// An episode's worth of subtitle lines, one call each, as a player would ask for them.
    func measureSubtitles() {
        running = true
        report = "\(UIDevice.current.systemName) \(UIDevice.current.systemVersion)\n"
        let engine = engine
        Task.detached(priority: .userInitiated) {
            let (translator, loadMs, error) = engine.translator("en")
            guard let translator else {
                await self.add("Falhou ao carregar: \(error)\n")
                await self.done()
                return
            }
            if loadMs > 0 { await self.add("Carregar en→pt: \(loadMs) ms\n") }
            let lines = 360
            for beam: UInt32 in [4, 1] {
                var times: [Int] = []
                var peak = 0
                var first = ""
                for index in 0..<lines {
                    let line = subtitleLines[index % subtitleLines.count]
                    let (out, ms) = engine.translate(translator, line, beam: beam)
                    times.append(ms)
                    peak = max(peak, memoryMB())
                    if index < subtitleLines.count { first += "\(line) → \(out)\n" }
                }
                let total = times.reduce(0, +)
                times.sort()
                await self.add("\n\(beam == 1 ? "Rápido" : "Melhor"): \(lines) falas em \(total / 1000) s; fala do meio \(times[lines / 2]) ms, mais lenta \(times[lines - 1]) ms; pico \(peak) MB; calor \(Self.heat())\n")
                if beam == 4 { await self.add(first) }
            }
            await self.done()
        }
    }

    private static func heat() -> String { ["normal", "morno", "quente", "crítico"][min(ProcessInfo.processInfo.thermalState.rawValue, 3)] }

    private func add(_ line: String) { report += line }

    private func done() {
        report += "\nTemperatura no fim: \(Self.heat())\n"
        running = false
    }
}

struct ContentView: View {
    @StateObject private var model = Model()
    @State private var text = ""
    @State private var lang = "en"

    var body: some View {
        NavigationStack {
            List {
                Section("Seu texto (opcional)") {
                    TextField("Cole uma descrição aqui", text: $text, axis: .vertical).lineLimit(3...8)
                    Picker("Idioma", selection: $lang) {
                        Text("Inglês").tag("en")
                        Text("Japonês").tag("ja")
                    }
                }
                Section {
                    Button(model.running ? "Medindo…" : "Medir") {
                        model.measure(text.isEmpty ? samples : [(lang, text)])
                    }
                    .disabled(model.running)
                    Button(model.running ? "Medindo…" : "Medir legendas (um episódio)") { model.measureSubtitles() }
                        .disabled(model.running)
                    if !model.report.isEmpty {
                        Button("Copiar resultado") { UIPasteboard.general.string = model.report }
                    }
                }
                if !model.report.isEmpty {
                    Section("Resultado") { Text(model.report).font(.footnote).textSelection(.enabled) }
                }
            }
            .navigationTitle("TinyTranslate")
        }
    }
}

@main
struct TinyTranslateTest: App {
    var body: some Scene {
        WindowGroup { ContentView() }
    }
}
