import XCTest
@testable import PatchTracker

/// The upload body is the one thing that has to match `web/apps-script/Code.gs` exactly, and the
/// one thing that cannot be re-derived once it is wrong in the wild: a stored session that carries
/// the wrong field name uploads nothing useful. These tests pin the shape, pin what must NOT be in
/// it, and pin that a nil fulfilment date serializes as an explicit null like the Android client.
final class SyncPayloadTests: XCTestCase {

    private func patch(
        _ name: String,
        awardedAtTime: Bool = true,
        fulfilledDate: String? = nil,
        optedForRaffle: Bool = false,
        feePaid: Bool = false
    ) -> SyncPatch {
        SyncPatch(
            name: name,
            awardedAtTime: awardedAtTime,
            fulfilledDate: fulfilledDate,
            optedForRaffle: optedForRaffle,
            feePaid: feePaid
        )
    }

    private func body(awards: [SyncAward]) -> SyncPayloadBody {
        SyncPayload.makeBody(
            syncId: "sync-abc",
            sessionName: "Summer 2026",
            createdDate: "2026-05-01",
            exportedAt: "2026-07-20",
            appVersionName: "1.0",
            appVersionCode: 8,
            awards: awards
        )
    }

    private func json(_ body: SyncPayloadBody) throws -> [String: Any] {
        let text = try XCTUnwrap(SyncPayload.encode(body))
        return try XCTUnwrap(JSONSerialization.jsonObject(with: Data(text.utf8)) as? [String: Any])
    }

    func testBodyCarriesTheShapeTheEndpointExpects() throws {
        let encoded = try json(body(awards: [
            SyncAward(
                playerNumber: "12345",
                division: "012",
                dateEarned: "2026-06-02",
                patches: [
                    patch("8-Ball on the Break"),
                    patch("Mini Slam", awardedAtTime: false, fulfilledDate: "2026-06-09"),
                    patch("Rackless", awardedAtTime: false, optedForRaffle: true)
                ]
            )
        ]))

        XCTAssertEqual(encoded["schema"] as? Int, SyncPayload.schema)
        XCTAssertEqual(encoded["syncId"] as? String, "sync-abc")
        XCTAssertEqual(encoded["platform"] as? String, "ios")
        XCTAssertEqual(encoded["appVersionName"] as? String, "1.0")
        XCTAssertEqual(encoded["appVersionCode"] as? Int, 8)

        let session = try XCTUnwrap(encoded["session"] as? [String: Any])
        XCTAssertEqual(session["name"] as? String, "Summer 2026")
        XCTAssertEqual(session["createdDate"] as? String, "2026-05-01")
        XCTAssertEqual(session["exportedAt"] as? String, "2026-07-20")

        let awards = try XCTUnwrap(encoded["awards"] as? [[String: Any]])
        XCTAssertEqual(awards.count, 1)
        XCTAssertEqual(awards[0]["playerNumber"] as? String, "12345")
        XCTAssertEqual(awards[0]["division"] as? String, "012")
        XCTAssertEqual(awards[0]["dateEarned"] as? String, "2026-06-02")

        let patches = try XCTUnwrap(awards[0]["patches"] as? [[String: Any]])
        XCTAssertEqual(patches.count, 3)
        XCTAssertEqual(patches[0]["name"] as? String, "8-Ball on the Break")
        XCTAssertEqual(patches[1]["fulfilledDate"] as? String, "2026-06-09")
        XCTAssertEqual(patches[2]["optedForRaffle"] as? Bool, true)
    }

    func testBodyCarriesEachLinesFeeMark() throws {
        let encoded = try json(body(awards: [
            SyncAward(
                playerNumber: "12345",
                division: "012",
                dateEarned: "2026-06-02",
                patches: [
                    patch("8-Ball on the Break"),
                    patch("Mini Slam", awardedAtTime: false, feePaid: true)
                ]
            )
        ]))

        let awards = try XCTUnwrap(encoded["awards"] as? [[String: Any]])
        let patches = try XCTUnwrap(awards[0]["patches"] as? [[String: Any]])
        XCTAssertEqual(patches[0]["feePaid"] as? Bool, false, "a first award carries no $1")
        XCTAssertEqual(patches[1]["feePaid"] as? Bool, true, "the repeat's $1 is marked collected")
    }

    func testBodyCarriesNothingButTheContract() throws {
        let award = SyncAward(
            playerNumber: "12345", division: "012", dateEarned: "2026-06-02", patches: [patch("Rackless")]
        )
        let encoded = try json(body(awards: [award]))

        XCTAssertEqual(
            Set(encoded.keys),
            ["schema", "syncId", "platform", "appVersionName", "appVersionCode", "session", "awards"]
        )
        let session = try XCTUnwrap(encoded["session"] as? [String: Any])
        XCTAssertEqual(Set(session.keys), ["name", "createdDate", "exportedAt"])

        let awardJSON = try XCTUnwrap((encoded["awards"] as? [[String: Any]])?.first)
        XCTAssertEqual(Set(awardJSON.keys), ["playerNumber", "division", "dateEarned", "patches"])

        let patchJSON = try XCTUnwrap((awardJSON["patches"] as? [[String: Any]])?.first)
        XCTAssertEqual(
            Set(patchJSON.keys),
            ["name", "awardedAtTime", "fulfilledDate", "optedForRaffle", "feePaid"]
        )

        let text = try XCTUnwrap(SyncPayload.encode(body(awards: [award])))
        XCTAssertFalse(text.contains("token"), "the token is added by SyncClient at send time")
        XCTAssertFalse(text.contains("cost"), "prices are the server's job")
    }

    func testFulfilledDateSerializesAsExplicitNull() throws {
        let text = try XCTUnwrap(SyncPayload.encode(body(awards: [
            SyncAward(playerNumber: "12345", division: "012", dateEarned: "2026-06-02", patches: [patch("Rackless")])
        ])))
        XCTAssertTrue(text.contains("\"fulfilledDate\":null"), text)
    }

    func testReporterBlockNamesTheRepWhenSet() throws {
        let body = SyncPayload.makeBody(
            syncId: "sync-abc",
            sessionName: "Summer 2026",
            createdDate: "2026-05-01",
            exportedAt: "2026-07-20",
            appVersionName: "1.0",
            appVersionCode: 8,
            reporterName: " Dana ",
            reporterPlayerNumber: " 12345 ",
            reporterDivisions: [" 012 "],
            awards: []
        )
        let encoded = try json(body)
        let reporter = try XCTUnwrap(encoded["reporter"] as? [String: Any])
        XCTAssertEqual(reporter["name"] as? String, "Dana")
        XCTAssertEqual(reporter["playerNumber"] as? String, "12345")
        XCTAssertEqual(reporter["divisions"] as? [String], ["012"])
        XCTAssertEqual(reporter["division"] as? String, "012")
        XCTAssertEqual(Set(reporter.keys), ["name", "playerNumber", "divisions", "division"])
    }

    func testDivisionsTravelAsAnArray() throws {
        // One token for a rep who covers several divisions; `division` is what an older
        // deployment fills awards from, so it may only be sent when it is unambiguous.
        let body = SyncPayload.makeBody(
            syncId: "sync-abc",
            sessionName: "Summer 2026",
            createdDate: "2026-05-01",
            exportedAt: "2026-07-20",
            appVersionName: "1.0",
            appVersionCode: 8,
            reporterDivisions: ["012", " 034 "],
            awards: []
        )
        let reporter = try XCTUnwrap(try json(body)["reporter"] as? [String: Any])
        XCTAssertEqual(reporter["divisions"] as? [String], ["012", "034"])
        XCTAssertNil(reporter["division"], "two divisions must not claim one")
    }

    func testLegacyDivisionIsSentOnlyForOne() throws {
        let body = SyncPayload.makeBody(
            syncId: "sync-abc",
            sessionName: "Summer 2026",
            createdDate: "2026-05-01",
            exportedAt: "2026-07-20",
            appVersionName: "1.0",
            appVersionCode: 8,
            reporterDivisions: ["013"],
            awards: []
        )
        let reporter = try XCTUnwrap(try json(body)["reporter"] as? [String: Any])
        XCTAssertEqual(reporter["division"] as? String, "013")
        XCTAssertEqual(reporter["divisions"] as? [String], ["013"])
    }

    func testUndivisionedAwardsListTheNumberPatchAndDay() {
        // The before-export warning lists what the rep already sees, not new data: the playe
        // number the sheet uses, the patches and the day they were earned.
        let withDivision = SyncAward(
            playerNumber: "12345", division: "012", dateEarned: "2026-06-02",
            patches: [patch("8-Ball on the Break")]
        )
        let noDivision = SyncAward(
            playerNumber: "12345", division: "", dateEarned: "2026-06-02",
            patches: [patch("Mini Slam"), patch("8-Ball on the Break")]
        )
        XCTAssertEqual(
            ["12345 · 8-Ball on the Break, Mini Slam · 2026-06-02"],
            SyncPayload.undivisionedAwards([noDivision, withDivision])
        )
        XCTAssertTrue(
            SyncPayload.undivisionedAwards([withDivision]).isEmpty,
            "an award with a division is not listed"
        )
    }

    func testReporterNumberTravelsWithoutAName() throws {
        // Reps are players: the roster number is the identity that survives a mistyped name.
        let body = SyncPayload.makeBody(
            syncId: "sync-abc",
            sessionName: "Summer 2026",
            createdDate: "2026-05-01",
            exportedAt: "2026-07-20",
            appVersionName: "1.0",
            appVersionCode: 8,
            reporterPlayerNumber: "67890",
            awards: []
        )
        let reporter = try XCTUnwrap(try json(body)["reporter"] as? [String: Any])
        XCTAssertEqual(reporter["playerNumber"] as? String, "67890")
        XCTAssertEqual(reporter["name"] as? String, "")
    }

    func testPlayerNumberMustBeFiveDigitsBeforeSending() {
        // The endpoint rejects the whole upload — every line — for a number that is not 5 digits,
        // so the phone must catch it first instead of letting a rep lose a session's upload.
        XCTAssertNil(SyncPayload.playerNumberProblem(""), "blank means no number")
        XCTAssertNil(SyncPayload.playerNumberProblem(" 12345 "), "surrounding spaces are trimmed")
        XCTAssertNotNil(SyncPayload.playerNumberProblem("1234"), "four digits")
        XCTAssertNotNil(SyncPayload.playerNumberProblem("123456"), "six digits")
        XCTAssertNotNil(SyncPayload.playerNumberProblem("1234a"), "letters")
        XCTAssertNotNil(SyncPayload.playerNumberProblem("012345"), "five digits and no more")
    }

    func testReporterNameMustBeFortyCharactersOrFewerBeforeSending() {
        // The endpoint trims the name and rejects the whole upload past 40 characters, so a long
        // name is caught here rather than allowed to silently block the session's upload.
        XCTAssertNil(SyncPayload.reporterNameProblem(""), "blank means no name")
        XCTAssertNil(
            SyncPayload.reporterNameProblem(String(repeating: "D", count: 40)),
            "40 characters is the limit"
        )
        XCTAssertNil(
            SyncPayload.reporterNameProblem("  " + String(repeating: "D", count: 40) + "  "),
            "it is the trimmed length that counts"
        )
        XCTAssertNotNil(
            SyncPayload.reporterNameProblem(String(repeating: "D", count: 41)),
            "41 characters"
        )
        XCTAssertEqual(
            "Your name in League Reporting must be 40 characters or fewer — the league report " +
                "would reject this upload.",
            SyncPayload.reporterNameProblem(String(repeating: "D", count: 41))
        )
    }

    func testDivisionListMustBeTenOrFewerAndThreeDigits() {
        // Same whole-upload rejection as the player number, so the same before-send check.
        XCTAssertNil(SyncPayload.divisionsProblem([]), "no divisions means no list")
        XCTAssertNil(SyncPayload.divisionsProblem([" 012 "]), "surrounding spaces are trimmed")
        XCTAssertNil(
            SyncPayload.divisionsProblem((0..<10).map { String(format: "0%02d", $0) }),
            "ten is allowed"
        )
        XCTAssertNotNil(
            SyncPayload.divisionsProblem((0..<11).map { String(format: "0%02d", $0) }),
            "eleven is too many"
        )
        XCTAssertNotNil(SyncPayload.divisionsProblem(["12"]), "two digits")
        XCTAssertNotNil(SyncPayload.divisionsProblem(["0123"]), "four digits")
        XCTAssertNotNil(SyncPayload.divisionsProblem(["01a"]), "letters")
        XCTAssertEqual(
            "Each division in League Reporting must be 3 digits (or blank) — the league report " +
                "would reject this upload.",
            SyncPayload.divisionsProblem(["12"])
        )
        XCTAssertEqual(
            "Up to 10 divisions can be listed in League Reporting — the league report would " +
                "reject this upload.",
            SyncPayload.divisionsProblem((0..<11).map { String(format: "0%02d", $0) })
        )
    }

    func testReporterBlockIsOmittedWhenBlank() throws {
        let encoded = try json(body(awards: []))
        XCTAssertNil(
            encoded["reporter"],
            "a phone that never filled the fields in must send the same body it always did"
        )
    }

    func testSeparateAwardsStaySeparate() throws {
        let encoded = try json(body(awards: [
            SyncAward(
                playerNumber: "12345", division: "012", dateEarned: "2026-06-02",
                patches: [patch("8-Ball on the Break")]
            ),
            SyncAward(
                playerNumber: "67890", division: "012", dateEarned: "2026-06-09",
                patches: [patch("9-Ball on the Break")]
            )
        ]))

        let awards = try XCTUnwrap(encoded["awards"] as? [[String: Any]])
        XCTAssertEqual(awards.count, 2)
        XCTAssertEqual(awards[1]["playerNumber"] as? String, "67890")
        XCTAssertEqual(awards[1]["dateEarned"] as? String, "2026-06-09")
    }
}

/// A pull's answer, read without a network: a deployment older than the app refuses the request as
/// an upload (`missing_syncId`), which must not look like an upload error on the phone.
final class PullResponseTests: XCTestCase {
    func testAnOldDeploymentAnswersLikeAnUpload() {
        XCTAssertEqual(
            SyncClient.pullResponse(Data(#"{"ok":false,"error":"missing_syncId"}"#.utf8)),
            .reportTooOld
        )
    }

    func testARefusalKeepsItsCode() {
        XCTAssertEqual(
            SyncClient.pullResponse(Data(#"{"ok":false,"error":"unknown_token"}"#.utf8)),
            .rejected(error: "unknown_token", detail: nil)
        )
    }

    func testASuccessKeepsTheBody() {
        let json = Data(#"{"ok":true,"sessions":[],"lines":[]}"#.utf8)
        XCTAssertEqual(SyncClient.pullResponse(json), .ok(json: json))
    }

    func testAnHtmlAnswerIsUnreachable() {
        XCTAssertEqual(
            SyncClient.pullResponse(Data("<!doctype html><html>Sign in</html>".utf8)),
            .unreachable(
                message: "The endpoint did not return JSON — check the /exec URL and that the " +
                    "deployment grants access to anyone"
            )
        )
    }
}

/// The restore's rules: what comes back, what is skipped, and that a carried-forward owed line
/// is not restored twice. Pure by design — no SwiftData store is built here.
final class RestorePlanTests: XCTestCase {
    private let json = Data("""
    {"ok":true,"schema":1,"reporterId":"rep-1","reporterName":"Dana",
     "reporterPlayerNumber":"12345","reporterDivisions":["012","034"],
     "sessions":[
      {"syncId":"s-new","name":"Fall 2026","createdDate":"2026-11-01",
       "exportedAt":"2026-11-01","uploadedAt":"2026-11-01T00:00:00.000Z","lineCount":2},
      {"syncId":"s-old","name":"Summer 2026","createdDate":"2026-05-01",
       "exportedAt":"2026-07-20","uploadedAt":"2026-07-20T00:00:00.000Z","lineCount":2}],
     "lines":[
      {"syncId":"s-old","playerNumber":"12345","division":"012",
       "dateEarned":"2026-06-02","patchName":"Mini Slam","awardedAtTime":false,
       "fulfilledDate":null,"optedForRaffle":false},
      {"syncId":"s-old","playerNumber":"12345","division":"012",
       "dateEarned":"2026-06-02","patchName":"8-Ball on the Break","awardedAtTime":true,
       "fulfilledDate":null,"optedForRaffle":false},
      {"syncId":"s-new","playerNumber":"12345","division":"012",
       "dateEarned":"2026-06-02","patchName":"Mini Slam","awardedAtTime":false,
       "fulfilledDate":null,"optedForRaffle":false},
      {"syncId":"s-new","playerNumber":"67890","division":"012",
       "dateEarned":"2026-11-05","patchName":"Rackless","awardedAtTime":true,
       "fulfilledDate":null,"optedForRaffle":false}]}
    """.utf8)

    private func plan(_ json: Data? = nil, existing: Set<String> = []) -> RestorePlanResult? {
        RestorePlan.of(json: json ?? self.json, existingSyncIds: existing)
    }

    func testSessionsComeBackOldestFirst() {
        XCTAssertEqual(plan()?.sessions.map(\.syncId), ["s-old", "s-new"])
    }

    func testAnOwedLineCarriedForwardIsKeptOnlyInTheNewerSession() {
        let result = plan()
        let older = result?.sessions.first { $0.syncId == "s-old" }
        let newer = result?.sessions.first { $0.syncId == "s-new" }
        XCTAssertEqual(older?.awards.flatMap(\.lines).count, 1)
        XCTAssertEqual(newer?.awards.flatMap(\.lines).count, 2)
        XCTAssertEqual(older?.awards.flatMap(\.lines).map(\.patchName), ["8-Ball on the Break"])
    }

    func testASessionThePhoneAlreadyHasIsSkipped() {
        let result = plan(existing: ["s-old"])
        XCTAssertEqual(result?.sessions.map(\.syncId), ["s-new"])
        XCTAssertEqual(result?.skipped, 1)
    }

    func testAnEmptySessionIsSkipped() {
        let onlyEmpty = Data(#"{"ok":true,"reporterName":"Dana","reporterPlayerNumber":"12345","reporterDivisions":[],"sessions":[{"syncId":"s-empty","name":"Fall 2026","createdDate":"2026-11-01"}],"lines":[]}"#.utf8)
        XCTAssertEqual(plan(onlyEmpty)?.sessions.count, 0)
    }

    func testTheIdentityComesBack() {
        XCTAssertEqual(
            plan()?.identity,
            RestoredIdentity(name: "Dana", playerNumber: "12345", divisions: ["012", "034"])
        )
    }

    func testBrokenJsonIsNoRestore() {
        XCTAssertNil(plan(Data("not json".utf8)))
    }

    func testALineWithoutFeePaidComesBackPaid() {
        let lines = plan()?.sessions.flatMap(\.awards).flatMap(\.lines) ?? []
        XCTAssertFalse(lines.isEmpty)
        XCTAssertTrue(lines.allSatisfy(\.repeatFeePaid), "every line in this fixture predates feePaid")
    }

    func testARestoredLineCarriesItsFeeMark() {
        let withFee = Data("""
        {"ok":true,"reporterName":"Dana","reporterPlayerNumber":"12345","reporterDivisions":[],
         "sessions":[{"syncId":"s-fee","name":"Fall 2026","createdDate":"2026-11-01"}],
         "lines":[
          {"syncId":"s-fee","playerNumber":"12345","division":"012",
           "dateEarned":"2026-11-02","patchName":"Mini Slam","awardedAtTime":false,
           "fulfilledDate":null,"optedForRaffle":false,"feePaid":true},
          {"syncId":"s-fee","playerNumber":"12345","division":"012",
           "dateEarned":"2026-11-02","patchName":"8-Ball on the Break","awardedAtTime":true,
           "fulfilledDate":null,"optedForRaffle":false,"feePaid":false}
         ]}
        """.utf8)
        let lines = plan(withFee)?.sessions.flatMap(\.awards).flatMap(\.lines) ?? []
        let byName = Dictionary(uniqueKeysWithValues: lines.map { ($0.patchName, $0.repeatFeePaid) })
        XCTAssertEqual(byName["Mini Slam"], true)
        XCTAssertEqual(byName["8-Ball on the Break"], false)
    }
}

/// A stub transport: answers every request through `handler`, recording what was sent so a test
/// can assert the token travelled in the body.
final class MockURLProtocol: URLProtocol {
    static var handler: ((URLRequest) throws -> (HTTPURLResponse, Data))?

    private static let lock = NSLock()
    private static var recorded: [URLRequest] = []

    static var requests: [URLRequest] {
        lock.lock()
        defer { lock.unlock() }
        return recorded
    }

    static func record(_ request: URLRequest) {
        lock.lock()
        recorded.append(request)
        lock.unlock()
    }

    static func reset() {
        lock.lock()
        recorded = []
        lock.unlock()
        handler = nil
    }

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        MockURLProtocol.record(request)
        guard let handler = MockURLProtocol.handler else {
            client?.urlProtocol(self, didFailWithError: URLError(.unknown))
            return
        }
        do {
            let (response, data) = try handler(request)
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            client?.urlProtocol(self, didLoad: data)
            client?.urlProtocolDidFinishLoading(self)
        } catch {
            client?.urlProtocol(self, didFailWithError: error)
        }
    }

    override func stopLoading() {}
}

/// Covers the three behaviours that are easy to get subtly wrong: the POST answered with a 302
/// (Apps Script always does this), success carried in the body rather than the status code, and the
/// token arriving in the body because request headers never reach `doPost`.
final class SyncClientTests: XCTestCase {
    private let endpoint = "https://script.google.com/macros/s/test/exec"

    override func setUp() {
        super.setUp()
        MockURLProtocol.reset()
    }

    override func tearDown() {
        MockURLProtocol.reset()
        super.tearDown()
    }

    private func makeClient() -> SyncClient {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [MockURLProtocol.self]
        return SyncClient(endpointURL: endpoint, session: URLSession(configuration: configuration))
    }

    private func respond(
        _ request: URLRequest,
        code: Int,
        body: String,
        headers: [String: String]? = nil
    ) -> (HTTPURLResponse, Data) {
        let url = request.url ?? URL(string: "https://example.invalid")!
        let response = HTTPURLResponse(url: url, statusCode: code, httpVersion: "HTTP/1.1", headerFields: headers)!
        return (response, Data(body.utf8))
    }

    /// `URLRequest.httpBody` is often nil inside a `URLProtocol` (the body lives in
    /// `httpBodyStream`), so read whichever one is present.
    private func bodyData(of request: URLRequest) -> Data {
        if let body = request.httpBody { return body }
        guard let stream = request.httpBodyStream else { return Data() }
        stream.open()
        defer { stream.close() }
        var data = Data()
        let bufferSize = 4096
        let buffer = UnsafeMutablePointer<UInt8>.allocate(capacity: bufferSize)
        defer { buffer.deallocate() }
        while true {
            let read = stream.read(buffer, maxLength: bufferSize)
            if read <= 0 { break }
            data.append(buffer, count: read)
        }
        return data
    }

    func testFollowsTheRedirectAndReportsSuccess() async throws {
        MockURLProtocol.handler = { request in
            if request.url?.host == "script.google.com" {
                return self.respond(
                    request,
                    code: 302,
                    body: "",
                    headers: ["Location": "https://script.googleusercontent.com/macros/echo?x=1"]
                )
            }
            return self.respond(request, code: 200, body: #"{"ok":true,"lines":4,"unpriced":["Rackless"]}"#)
        }

        let result = await makeClient().upload(payload: #"{"schema":1,"syncId":"s1"}"#, token: "tok-123")

        // The 302 carries no body, so success can only come from the redirect target.
        XCTAssertEqual(result, SyncResult.uploaded(lineCount: 4, unpriced: ["Rackless"]))
        XCTAssertGreaterThanOrEqual(MockURLProtocol.requests.count, 2, "expected the POST and then the redirected GET")
        XCTAssertEqual(MockURLProtocol.requests.last?.url?.host, "script.googleusercontent.com")
        XCTAssertEqual(MockURLProtocol.requests.last?.httpMethod, "GET", "the one-time URL is fetched, not posted to")

        let post = try XCTUnwrap(MockURLProtocol.requests.first)
        XCTAssertEqual(post.httpMethod, "POST")
        // The token must be in the body: Apps Script's doPost cannot read headers at all.
        let body = String(data: bodyData(of: post), encoding: .utf8) ?? ""
        XCTAssertTrue(body.contains("\"token\":\"tok-123\""), "token missing from body: \(body)")
        XCTAssertTrue(body.contains("\"syncId\":\"s1\""), "payload field lost: \(body)")
    }

    func testReadsFailureFromTheBodyNotTheStatus() async {
        MockURLProtocol.handler = { request in
            self.respond(request, code: 200, body: #"{"ok":false,"error":"unknown_token"}"#)
        }

        let result = await makeClient().upload(payload: #"{"schema":1}"#, token: "bad")

        XCTAssertEqual(result, SyncResult.rejected(error: "unknown_token", detail: nil))
    }

    func testTreatsANonJsonAnswerAsUnreachable() async {
        MockURLProtocol.handler = { request in
            self.respond(request, code: 200, body: "<!doctype html><html>Sign in</html>")
        }

        let result = await makeClient().upload(payload: #"{"schema":1}"#, token: "t")

        switch result {
        case .unreachable:
            break
        default:
            XCTFail("expected unreachable, got \(result)")
        }
    }

    func testReportsAnHttpErrorRatherThanCallingItSuccess() async {
        MockURLProtocol.handler = { request in
            self.respond(request, code: 500, body: "boom")
        }

        let result = await makeClient().upload(payload: #"{"schema":1}"#, token: "t")

        switch result {
        case .unreachable:
            break
        default:
            XCTFail("expected unreachable, got \(result)")
        }
    }

    func testGivesUpOnARedirectLoop() async {
        MockURLProtocol.handler = { request in
            self.respond(
                request,
                code: 302,
                body: "",
                headers: ["Location": "https://script.google.com/macros/s/test/exec"]
            )
        }

        let result = await makeClient().upload(payload: #"{"schema":1}"#, token: "t")

        switch result {
        case .unreachable(let message):
            XCTAssertTrue(message.contains("redirected"), message)
        default:
            XCTFail("expected unreachable, got \(result)")
        }
    }

    func testRefusesToSendWithoutAURL() async {
        let result = await SyncClient(endpointURL: "   ").upload(payload: #"{"schema":1}"#, token: "t")

        switch result {
        case .unreachable:
            break
        default:
            XCTFail("expected unreachable, got \(result)")
        }
    }
}

/// The League Report section's gate: an open session can be synced, an empty one only once it
/// has had a successful upload, and a finalized one only while its prepared body is waiting.
final class SyncGateTests: XCTestCase {
    func testAnOpenSessionWithLinesIsReady() {
        XCTAssertEqual(
            SyncGate.of(finalized: false, lineCount: 1, uploadedBefore: false, anyUnsynced: true, hasPendingUpload: false),
            .ready
        )
    }

    func testAnEmptyOpenSessionNeverSyncedIsHidden() {
        XCTAssertEqual(
            SyncGate.of(finalized: false, lineCount: 0, uploadedBefore: false, anyUnsynced: false, hasPendingUpload: false),
            .hidden
        )
    }

    func testAnEmptyOpenSessionSyncedBeforeIsReady() {
        // It can still clear its rows on the sheet after the rep removed every award.
        XCTAssertEqual(
            SyncGate.of(finalized: false, lineCount: 0, uploadedBefore: true, anyUnsynced: false, hasPendingUpload: false),
            .ready
        )
    }

    func testAFinalizedSessionWithAPreparedBodyIsReady() {
        XCTAssertEqual(
            SyncGate.of(finalized: true, lineCount: 1, uploadedBefore: true, anyUnsynced: false, hasPendingUpload: true),
            .ready
        )
    }

    func testAFinalizedSessionWithNothingPreparedSaysNothingToSync() {
        XCTAssertEqual(
            SyncGate.of(finalized: true, lineCount: 1, uploadedBefore: true, anyUnsynced: false, hasPendingUpload: false),
            .nothingToSync
        )
    }

    func testAnOpenSessionWithAnUnsyncedLineIsReady() {
        // Uploaded before, and one award changed since, so that change still has to reach the sheet.
        XCTAssertEqual(
            SyncGate.of(finalized: false, lineCount: 2, uploadedBefore: true, anyUnsynced: true, hasPendingUpload: false),
            .ready
        )
    }

    func testAnOpenSessionWithEveryLineSyncedHasNothingToSync() {
        XCTAssertEqual(
            SyncGate.of(finalized: false, lineCount: 2, uploadedBefore: true, anyUnsynced: false, hasPendingUpload: false),
            .nothingToSync
        )
    }

    func testAnEmptySessionNeverUploadedIsHiddenAndAnUploadedOneCanClear() {
        XCTAssertEqual(
            SyncGate.of(finalized: false, lineCount: 0, uploadedBefore: false, anyUnsynced: false, hasPendingUpload: false),
            .hidden
        )
        XCTAssertEqual(
            SyncGate.of(finalized: false, lineCount: 0, uploadedBefore: true, anyUnsynced: false, hasPendingUpload: false),
            .ready
        )
    }
}

/// Deleting an event in an open session unmarks the session's remaining lines, so the next tap
/// rewrites the session and the deleted rows leave the sheet. Plain, uninserted models, so no store.
final class SyncMarksTests: XCTestCase {
    func testDeletingAnEventUnmarksTheSessionsOtherEventsOnly() {
        let session = Session(name: "Fall 2026", createdDate: .now)
        let deleted = PatchAwardEvent(division: "012", dateEarned: .now, player: nil, session: session)
        let kept = PatchAwardEvent(division: "012", dateEarned: .now, player: nil, session: session)
        let keptLine = PatchAwardLine(awardedAtTime: true, event: kept, patchType: nil)
        keptLine.syncedAt = .now
        let deletedLine = PatchAwardLine(awardedAtTime: true, event: deleted, patchType: nil)
        deletedLine.syncedAt = .now
        // Both sides by hand: SwiftData only fills an inverse array on an inserted model, and
        // these are plain, uninserted fixtures.
        session.events = [deleted, kept]

        XCTAssertEqual(
            SyncMarks.eventsToUnmark(except: deleted).map(\.persistentModelID),
            [kept.persistentModelID]
        )
    }
}

/// The $1 repeat fee: which card is a repeat by the list's own rule, and the form's version of it
/// against its unsaved cards. The rule lives in `RepeatRules` so the list and the form cannot
/// disagree; these tests build plain, uninserted models so they need no store. They cannot run on this
/// machine (`ios-ci` owns the real run), so they moved here with the rule itself.
final class RepeatRulesTests: XCTestCase {
    private func day(_ offset: Int) -> Date {
        Date(timeIntervalSince1970: 1_800_000_000 + Double(offset) * 86_400)
    }

    private let player = Player(name: "Dana", playerNumber: "12345")
    private let session = Session(name: "Fall 2026", createdDate: .distantPast)
    private let patch = PatchType(name: "Mini Slam")

    /// One saved award line on its own event, carrying `patchType` on `division` and `dateEarned`.
    private func line(
        patchType: PatchType,
        division: String = "012",
        dateEarned: Date
    ) -> PatchAwardLine {
        let event = PatchAwardEvent(
            division: division,
            dateEarned: dateEarned,
            player: player,
            session: session
        )
        let saved = PatchAwardLine(awardedAtTime: true, event: event, patchType: patchType)
        event.lines = [saved]
        return saved
    }

    private func draft(
        patchType: PatchType?,
        division: String = "012",
        dateEarned: Date
    ) -> RepeatRules.DraftLineKey {
        RepeatRules.DraftLineKey(
            player: player.persistentModelID,
            session: session.persistentModelID,
            division: division,
            patch: patchType?.persistentModelID,
            dateEarned: dateEarned
        )
    }

    func testTheFirstAwardOfAPatchIsFreeAndLaterOnesAreRepeats() {
        let first = line(patchType: patch, dateEarned: day(1))
        let second = line(patchType: patch, dateEarned: day(2))
        let laterEvent = line(patchType: patch, dateEarned: day(2))
        let different = line(patchType: PatchType(name: "Rackless"), dateEarned: day(1))
        let otherDivision = line(patchType: patch, division: "034", dateEarned: day(1))
        XCTAssertEqual(
            RepeatRules.repeatLineIDs(in: [first, second, laterEvent, different, otherDivision]),
            [second.persistentModelID, laterEvent.persistentModelID]
        )
    }

    func testASecondIdenticalDraftCardIsARepeatAndTheFirstIsNot() {
        let key = draft(patchType: patch, dateEarned: day(1))
        XCTAssertEqual(
            RepeatRules.draftRepeatIndices(saved: [], drafts: [key, key], editedEventID: nil),
            [1]
        )
    }

    func testADraftMatchingASavedLineIsARepeatAndADifferentPatchIsNot() {
        let saved = line(patchType: patch, dateEarned: day(1))
        let same = draft(patchType: patch, dateEarned: day(2))
        let different = draft(patchType: PatchType(name: "Rackless"), dateEarned: day(2))
        XCTAssertEqual(
            RepeatRules.draftRepeatIndices(saved: [saved], drafts: [same, different], editedEventID: nil),
            [0]
        )
    }

    func testEditingAnEventsOwnFirstAwardIsNotARepeat() {
        // Editing an entry re-inserts its own lines on save, so they are not "other" awards.
        let own = line(patchType: patch, dateEarned: day(1))
        let sameCard = draft(patchType: patch, dateEarned: day(2))
        XCTAssertEqual(
            RepeatRules.draftRepeatIndices(
                saved: [own],
                drafts: [sameCard],
                editedEventID: own.event?.persistentModelID
            ),
            []
        )
    }

    func testASavedLineOnTheDraftsDateCountsBeforeTheDraft() {
        let savedSameDate = line(patchType: patch, dateEarned: day(1))
        let sameDate = draft(patchType: patch, dateEarned: day(1))
        XCTAssertEqual(
            RepeatRules.draftRepeatIndices(
                saved: [savedSameDate],
                drafts: [sameDate],
                editedEventID: nil
            ),
            [0]
        )
    }

    func testAnUnpaidRepeatCannotBeMarkedAwardedAndARaffleIsExempt() {
        XCTAssertFalse(RepeatRules.mayMarkAwarded(isRepeat: true, repeatFeePaid: false))
        XCTAssertTrue(RepeatRules.mayMarkAwarded(isRepeat: true, repeatFeePaid: true))
        XCTAssertTrue(RepeatRules.mayMarkAwarded(isRepeat: false, repeatFeePaid: false))
    }

    func testARepeatTakenInsteadOfTheRaffleShowsNoFee() {
        // The player who takes the raffle instead of the patch is receiving nothing, so there is no $1.
        XCTAssertFalse(RepeatRules.feeShown(isRepeat: true, raffleInsteadOfPatch: true))
        XCTAssertTrue(RepeatRules.feeShown(isRepeat: true, raffleInsteadOfPatch: false))
        XCTAssertFalse(RepeatRules.feeShown(isRepeat: false, raffleInsteadOfPatch: false))
    }

    func testAnAwardedRepeatThatAlsoEnteredTheRaffleStillOwesItsFee() {
        // The raffle is an add-on: taking the patch as well means the repeat's $1 is still due.
        let takenAndRaffled = RepeatRules.feeShown(isRepeat: true, raffleInsteadOfPatch: false)
        XCTAssertTrue(takenAndRaffled)
        XCTAssertFalse(RepeatRules.mayMarkAwarded(isRepeat: takenAndRaffled, repeatFeePaid: false))
        XCTAssertTrue(RepeatRules.shouldOfferCollect(isRepeat: true, repeatFeePaid: false, raffleInsteadOfPatch: false))
    }

    func testTwoBlankDraftCardsAreNeverRepeats() {
        let blank = draft(patchType: nil, dateEarned: day(1))
        XCTAssertEqual(
            RepeatRules.draftRepeatIndices(saved: [], drafts: [blank, blank], editedEventID: nil),
            []
        )
    }

    func testACarriedOwedSavedLineAndAnotherDivisionNeverMakeADraftARepeat() {
        // A patch carried into a session was earned before it: it is not "other" for that session.
        let carriedSession = Session(name: "Fall 2026", createdDate: day(2))
        let carriedEvent = PatchAwardEvent(
            division: "012",
            dateEarned: day(0),
            player: player,
            session: carriedSession
        )
        let carried = PatchAwardLine(awardedAtTime: true, event: carriedEvent, patchType: patch)
        carriedEvent.lines = [carried]
        XCTAssertEqual(
            RepeatRules.draftRepeatIndices(
                saved: [carried],
                drafts: [draft(patchType: patch, dateEarned: day(2))],
                editedEventID: nil
            ),
            []
        )

        let otherDivision = line(patchType: patch, division: "034", dateEarned: day(1))
        XCTAssertEqual(
            RepeatRules.draftRepeatIndices(
                saved: [otherDivision],
                drafts: [draft(patchType: patch, dateEarned: day(2))],
                editedEventID: nil
            ),
            []
        )
    }

    func testAnUnpaidRepeatOffersCollectEvenWhenItIsAwarded() {
        // An awarded repeat whose $1 is uncollected must be settlable from the list, and a raffle
        // repeat owes no fee at all.
        XCTAssertTrue(RepeatRules.shouldOfferCollect(isRepeat: true, repeatFeePaid: false, raffleInsteadOfPatch: false))
        XCTAssertFalse(RepeatRules.shouldOfferCollect(isRepeat: true, repeatFeePaid: true, raffleInsteadOfPatch: false))
        XCTAssertFalse(RepeatRules.shouldOfferCollect(isRepeat: true, repeatFeePaid: false, raffleInsteadOfPatch: true))
        XCTAssertFalse(RepeatRules.shouldOfferCollect(isRepeat: false, repeatFeePaid: false, raffleInsteadOfPatch: false))
    }

    func testAPaidRepeatShowsTheQuietPaidMark() {
        XCTAssertTrue(RepeatRules.showsPaidMark(isRepeat: true, repeatFeePaid: true, raffleInsteadOfPatch: false))
        XCTAssertFalse(RepeatRules.showsPaidMark(isRepeat: true, repeatFeePaid: false, raffleInsteadOfPatch: false))
        XCTAssertFalse(RepeatRules.showsPaidMark(isRepeat: true, repeatFeePaid: true, raffleInsteadOfPatch: true))
        XCTAssertFalse(RepeatRules.showsPaidMark(isRepeat: false, repeatFeePaid: true, raffleInsteadOfPatch: false))
    }

    func testAnAwardedUnpaidRepeatCannotBeSavedWhileARaffleOrPaidRepeatCan() {
        XCTAssertFalse(RepeatRules.mayMarkAwarded(isRepeat: RepeatRules.feeShown(isRepeat: true, raffleInsteadOfPatch: false), repeatFeePaid: false))
        XCTAssertTrue(RepeatRules.mayMarkAwarded(isRepeat: RepeatRules.feeShown(isRepeat: true, raffleInsteadOfPatch: false), repeatFeePaid: true))
        XCTAssertTrue(RepeatRules.mayMarkAwarded(isRepeat: RepeatRules.feeShown(isRepeat: true, raffleInsteadOfPatch: true), repeatFeePaid: false))
    }
}
