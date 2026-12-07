import AppIntents
#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif

/// The Live Activity's "Hide": the outage gets no countdown again. A live activity intent runs
/// in the app's process, which ends the activity.
struct HideLiveIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "live_hide"
    static let isDiscoverable = false

    @Parameter(title: "live_hide")
    var scheduleKey: String

    @Parameter(title: "live_hide")
    var startMs: Int

    init() {}

    init(scheduleKey: String, startMs: Int) {
        self.scheduleKey = scheduleKey
        self.startMs = startMs
    }

    func perform() async throws -> some IntentResult {
        AppleLive.shared.dismiss(scheduleKey: scheduleKey, startMs: Int64(startMs))

        #if SVITLOGRAF_UI
        await LiveActivities.refresh()
        #endif

        return .result()
    }
}
