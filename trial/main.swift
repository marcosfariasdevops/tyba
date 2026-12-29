import Foundation
// the class of the app, with the protocol its Kotlin framework brings
protocol TinyTranslateClient {}
let client = LinkedTinyTranslate()
let folder = CommandLine.arguments[1]
let names = ["core", "en", "en_in", "pt", "pt_out"].map { "\(folder)/\($0).ttpack" }
print(client.load(files: [String](repeating: "nowhere", count: 5), language: "pt") { print("refused:", $0) })
let model = client.load(files: names, language: "pt-BR") { print("failed:", $0) }
print(client.translate(model: model, text: "Good morning!") ?? "nothing")
client.free(model: model)
if folder == "never" { print(mpv_create() as Any) }
