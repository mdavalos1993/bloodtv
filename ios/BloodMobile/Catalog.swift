import Foundation

struct Channel: Decodable, Identifiable {
    let name: String
    let url: String
    let group: String?
    var id: String { url }

    static func source(_ raw: String) -> URL? {
        let value = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: value), url.scheme?.lowercased() == "https",
              let host = url.host, !host.isEmpty else { return nil }
        return url
    }
}

enum Catalog {
    enum Failure: Error { case invalid, tooLarge }
    private struct Payload: Decodable { let channels: [Channel] }

    static func load(_ url: URL) async throws -> [Channel] {
        let limit = 8 * 1024 * 1024
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 20
        let session = URLSession(configuration: config)
        defer { session.invalidateAndCancel() }
        let (bytes, response) = try await session.bytes(from: url)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
              http.url?.scheme == "https" else { throw Failure.invalid }
        guard response.expectedContentLength <= Int64(limit) else { throw Failure.tooLarge }
        var data = Data()
        for try await byte in bytes {
            guard data.count < limit else { throw Failure.tooLarge }
            data.append(byte)
        }
        try Task.checkCancellation()
        return try decode(data, source: url)
    }

    static func decode(_ data: Data, source: URL) throws -> [Channel] {
        guard !data.isEmpty else { throw Failure.invalid }
        // A direct HLS manifest is a single stream, not a catalog of segments.
        if data.range(of: Data("#EXT-X-".utf8)) != nil {
            return [Channel(name: source.host ?? "HLS", url: source.absoluteString, group: nil)]
        }
        let json = try data.withUnsafeBytes { buffer -> Data in
            guard let base = buffer.bindMemory(to: UInt8.self).baseAddress else { throw Failure.invalid }
            blood_thread_enter()
            defer { blood_thread_leave() }
            var length: UInt64 = 0
            guard let output = bloodtv_parse_m3u_json(base, numericCast(buffer.count), &length) as UnsafeMutablePointer<UInt8>? else {
                throw Failure.invalid
            }
            defer { bloodtv_free(output) }
            guard length > 0, length <= UInt64(Int.max) else { throw Failure.invalid }
            return Data(bytes: output, count: Int(length))
        }
        var seen = Set<String>()
        let rows = try JSONDecoder().decode(Payload.self, from: json).channels.filter {
            Channel.source($0.url) != nil && seen.insert($0.url).inserted
        }
        guard !rows.isEmpty else { throw Failure.invalid }
        return rows
    }
}
