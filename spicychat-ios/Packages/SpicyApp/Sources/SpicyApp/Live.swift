import Foundation
import JoiKit

/// Reads a stream of the server for as long as its task lives: it connects again when the connection ends, soon at first and then more seldom.
enum Live {
    /// - Parameters:
    ///   - connected: told each time a connection stands; what was missed meanwhile is read there.
    ///   - lost: told when it ended, before the wait, and when the task is cancelled.
    ///   - event: told of each event, in turn.
    @MainActor static func run(_ api: any SpicyAPI, _ path: String, pause: Duration = .seconds(1), connected: () async -> Void,
                               lost: () -> Void = {}, event: (ServerEvent) -> Void) async {
        var wait = pause
        while !Task.isCancelled {
            do {
                let events = try await api.events(path)
                await connected()
                for try await next in events {
                    wait = pause
                    event(next)
                }
            } catch let error as ServerError where error.status == 404 || error.status == 409 || error.status == 401 {
                // what it is about is not there, or the pairing is over: no use in asking again
                lost()
                return
            } catch {
                // connects again below
            }
            lost()
            if Task.isCancelled { return }
            try? await Task.sleep(for: wait)
            wait = min(wait * 2, .seconds(30))
        }
    }
}
