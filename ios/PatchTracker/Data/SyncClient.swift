import Foundation

/// What happened when a session was offered to the reporting endpoint.
enum SyncResult: Equatable {
    /// Stored on the sheet. `unpriced` lists patch names the league has no price for yet.
    case uploaded(lineCount: Int, unpriced: [String])

    /// The endpoint answered and understood the request, but refused it — `{"ok": false}`.
    /// `error` is the machine-readable code (`unknown_token`, `invalid_player_number`, …), which
    /// is actionable, so it is worth showing rather than hiding behind "upload failed".
    case rejected(error: String, detail: String?)

    /// The request never produced a usable answer: no URL, offline, timeout, HTML error page.
    case unreachable(message: String)
}

/// Posts a finished session to the league reporting endpoint.
///
/// Three things here are not obvious, two of which are Apps Script's fault:
///  1. the token goes in the JSON body, because `doPost(e)` cannot see request headers at all;
///  2. success has to be read from the body's `ok` field, because the endpoint always answers
///     HTTP 200 and cannot set a status code;
///  3. a POST is answered with a 302 to a one-time `script.googleusercontent.com` URL that serves
///     the body over GET. `URLSession` follows that by itself (and, per RFC 9110, turns the
///     follow-up into a GET without the body), so unlike the Android `HttpURLConnection` client
///     there is nothing to walk by hand here — the request that finally answers carries the body.
struct SyncClient {
    let endpointURL: String
    private let session: URLSession

    /// `session` is injectable so tests can hand in a `URLSessionConfiguration` with a stub
    /// `URLProtocol` registered.
    init(endpointURL: String, session: URLSession = .shared) {
        self.endpointURL = endpointURL
        self.session = session
    }

    func upload(payload: String, token: String) async -> SyncResult {
        let trimmedURL = endpointURL.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedURL.isEmpty else { return .unreachable("No reporting URL is set") }
        guard let url = URL(string: trimmedURL) else {
            return .unreachable("The reporting URL isn't a valid address")
        }
        let scheme = url.scheme?.lowercased() ?? ""
        guard scheme == "https" || scheme == "http" else {
            return .unreachable("The reporting URL must start with https://")
        }
        // The token is added here rather than in SyncPayload so the copy waiting on disk holds no
        // secret. An unparseable pending file is not a network problem, hence its own message.
        guard let body = Self.addingToken(to: payload, token: token) else {
            return .unreachable("Saved upload is not valid JSON")
        }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 20
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.httpBody = body

        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse else {
                return .unreachable("Unexpected response from the reporting endpoint")
            }
            guard (200...299).contains(http.statusCode) else {
                return .unreachable("HTTP \(http.statusCode) from the reporting endpoint")
            }
            return Self.parse(data)
        } catch {
            return .unreachable(Self.message(for: error))
        }
    }

    // MARK: - Body handling

    private static func addingToken(to payload: String, token: String) -> Data? {
        guard var object = (try? JSONSerialization.jsonObject(with: Data(payload.utf8))) as? [String: Any] else {
            return nil
        }
        object["token"] = token
        return try? JSONSerialization.data(withJSONObject: object)
    }

    private static func parse(_ data: Data) -> SyncResult {
        guard let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            return .unreachable(
                "The endpoint did not return JSON — check the /exec URL and that the deployment " +
                "grants access to anyone"
            )
        }

        guard (object["ok"] as? Bool) == true else {
            let error = (object["error"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "unknown_error"
            let detail = (object["detail"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            return .rejected(error: error, detail: detail)
        }

        let lineCount = object["lines"] as? Int ?? 0
        let unpriced = object["unpriced"] as? [String] ?? []
        return .uploaded(lineCount: lineCount, unpriced: unpriced)
    }

    private static func message(for error: Error) -> String {
        guard let urlError = error as? URLError else { return error.localizedDescription }
        switch urlError.code {
        case .notConnectedToInternet, .networkConnectionLost:
            return "no internet connection"
        case .timedOut:
            return "the request timed out"
        case .cannotFindHost, .cannotConnectToHost, .dnsLookupFailed:
            return "couldn't reach that address"
        case .appTransportSecurityRequiresSecureConnection:
            return "the report URL must start with https://"
        default:
            return urlError.localizedDescription
        }
    }
}
