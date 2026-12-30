import Foundation

let source = URL(string: "https://example.org/list.m3u")!
let list = """
#EXTM3U
#EXTINF:-1 group-title="Música",Señal 1
https://example.org/one.m3u8
#EXTINF:-1,Duplicate
https://example.org/one.m3u8
#EXTINF:-1,Unsupported
http://example.org/two.m3u8
"""
let rows = try Catalog.decode(Data(list.utf8), source: source)
precondition(rows.count == 1 && rows[0].name == "Señal 1" && rows[0].group == "Música")
let hls = try Catalog.decode(Data("#EXTM3U\n#EXT-X-TARGETDURATION:10\n".utf8), source: source)
precondition(hls.count == 1 && hls[0].url == source.absoluteString)
precondition((try? Catalog.decode(Data(), source: source)) == nil)
precondition(Channel.source("file:///etc/hosts") == nil)
print("Catalog checks passed")
