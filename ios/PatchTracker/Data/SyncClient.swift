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

/// What happened when a device asked the report for its own rows — the restore's read.
enum PullResult: Equatable {
    /// The endpoint's answer, unmodified — `RestorePlan` reads it.
    case ok(json: Data)

    /// The endpoint refused the read, with its machine-readable code (`unknown_token`, …).
    case rejected(error: String, detail: String?)

    /// The deployment is older than this app: it has no `pull` action, read the request as an
    /// upload and refused it with `missing_syncId` before writing anything.
    case reportTooOld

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
///     the body over GET. That hop is walked here by hand, the same shape as the Android client:
///     URLSession's automatic following works on Apple platforms but is invisible to a test and
///     is not implemented the same way by other Foundation builds, whereas an explicit walk is
///     verifiable — and if a platform does follow the redirect anyway, the loop simply sees the
///     200 and parses it.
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
        guard !trimmedURL.isEmpty else { return .unreachable(message: "No reporting URL is set") }
        guard let url = URL(string: trimmedURL) else {
            return .unreachable(message: "The reporting URL isn't a valid address")
        }
        let scheme = url.scheme?.lowercased() ?? ""
        guard scheme == "https" || scheme == "http" else {
            return .unreachable(message: "The reporting URL must start with https://")
        }
        // The token is added here rather than in SyncPayload so the copy waiting on disk holds no
        // secret. An unparseable pending file is not a network problem, hence its own message.
        guard let body = Self.addingToken(to: payload, token: token) else {
            return .unreachable(message: "Saved upload is not valid JSON")
        }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = Self.timeout
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.httpBody = body

        do {
            var (data, response) = try await session.data(for: request, delegate: Self.redirectBlocker)
            var hops = 0
            while let http = response as? HTTPURLResponse, (300...308).contains(http.statusCode) {
                guard hops < Self.maxRedirects else {
                    return .unreachable(
                        message: "The endpoint redirected more than \(Self.maxRedirects) times"
                    )
                }
                guard let location = http.value(forHTTPHeaderField: "Location"),
                      let next = URL(string: location, relativeTo: http.url) else {
                    return .unreachable(message: "The endpoint redirected without a Location")
                }
                // Apps Script's one-time URL serves the answer over GET, so this hop has no body.
                var hop = URLRequest(url: next.absoluteURL)
                hop.httpMethod = "GET"
                hop.timeoutInterval = Self.timeout
                hop.setValue("application/json", forHTTPHeaderField: "Accept")
                (data, response) = try await session.data(for: hop, delegate: Self.redirectBlocker)
                hops += 1
            }

            guard let http = response as? HTTPURLResponse else {
                return .unreachable(message: "Unexpected response from the reporting endpoint")
            }
            guard (200...299).contains(http.statusCode) else {
                return .unreachable(message: "HTTP \(http.statusCode) from the reporting endpoint")
            }
            return Self.parse(data)
        } catch {
            return .unreachable(message: Self.message(for: error))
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
                message: "The endpoint did not return JSON — check the /exec URL and that the deployment " +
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

    // MARK: - Pulling

    /// Reads back everything this token has on the sheet — the replacement phone's restore.
    ///
    /// The same three Apps Script quirks as `upload` apply: the token rides in the body, success
    /// is the body's `ok` field rather than the status code, and the POST is answered with a 302
    /// to a one-time URL that serves the answer over GET. The walk is repeated rather than shared
    /// so a change to an upload can never silently change what a restore reads.
    func pull(token: String) async -> PullResult {
        let trimmedURL = endpointURL.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedURL.isEmpty else { return .unreachable(message: "No reporting URL is set") }
        guard let url = URL(string: trimmedURL) else {
            return .unreachable(message: "The reporting URL isn't a valid address")
        }
        let scheme = url.scheme?.lowercased() ?? ""
        guard scheme == "https" || scheme == "http" else {
            return .unreachable(message: "The reporting URL must start with https://")
        }
        let object: [String: Any] = [
            "schema": SyncPayload.schema,
            "token": token,
            "action": "pull",
        ]
        guard let body = try? JSONSerialization.data(withJSONObject: object) else {
            return .unreachable(message: "The restore request could not be built")
        }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = Self.timeout
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.httpBody = body

        do {
            var (data, response) = try await session.data(for: request, delegate: Self.redirectBlocker)
            var hops = 0
            while let http = response as? HTTPURLResponse, (300...308).contains(http.statusCode) {
                guard hops < Self.maxRedirects else {
                    return .unreachable(
                        message: "The endpoint redirected more than \(Self.maxRedirects) times"
                    )
                }
                guard let location = http.value(forHTTPHeaderField: "Location"),
                      let next = URL(string: location, relativeTo: http.url) else {
                    return .unreachable(message: "The endpoint redirected without a Location")
                }
                var hop = URLRequest(url: next.absoluteURL)
                hop.httpMethod = "GET"
                hop.timeoutInterval = Self.timeout
                hop.setValue("application/json", forHTTPHeaderField: "Accept")
                (data, response) = try await session.data(for: hop, delegate: Self.redirectBlocker)
                hops += 1
            }

            guard let http = response as? HTTPURLResponse else {
                return .unreachable(message: "Unexpected response from the reporting endpoint")
            }
            guard (200...299).contains(http.statusCode) else {
                return .unreachable(message: "HTTP \(http.statusCode) from the reporting endpoint")
            }
            return Self.pullResponse(data)
        } catch {
            return .unreachable(message: Self.message(for: error))
        }
    }

    /// Reads a pull's answer. Split from `pull` so the mapping is testable with no network.
    ///
    /// An older deployment ignores `action`, reads the request as an upload and refuses it with
    /// `missing_syncId` before writing anything — that is the report being older than the app,
    /// not a bad request from it.
    static func pullResponse(_ data: Data) -> PullResult {
        guard let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
            return .unreachable(
                message: "The endpoint did not return JSON — check the /exec URL and that the deployment " +
                    "grants access to anyone"
            )
        }
        guard (object["ok"] as? Bool) == true else {
            let error = (object["error"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "unknown_error"
            if error == "missing_syncId" { return .reportTooOld }
            let detail = (object["detail"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            return .rejected(error: error, detail: detail)
        }
        return .ok(json: data)
    }

    // MARK: - Redirects

    /// Stops `URLSession` following a redirect on its own so `upload` can walk the hop explicitly
    /// and refuse a loop. Returning nil hands the 3xx response back unchanged.
    private final class RedirectBlocker: NSObject, URLSessionTaskDelegate {
        func urlSession(
            _ session: URLSession,
            task: URLSessionTask,
            willPerformHTTPRedirection response: HTTPURLResponse,
            newRequest request: URLRequest,
            completionHandler: @escaping (URLRequest?) -> Void
        ) {
            completionHandler(nil)
        }
    }

    private static let redirectBlocker = RedirectBlocker()
    private static let maxRedirects = 3
    private static let timeout: TimeInterval = 20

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
