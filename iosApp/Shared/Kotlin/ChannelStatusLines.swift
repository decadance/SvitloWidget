#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif

extension L10n {
    /// What the channel's check found, one fact per line, like the app's SvitloBot segment.
    func lines(_ status: ChannelStatus) -> [String] {
        switch status {
        case let failed as ChannelStatusFailed:
            return [text("share_failed", failed.reason)]
        case let noPosts as ChannelStatusNoPosts:
            return [text("share_no_posts", noPosts.title)]
        case let known as ChannelStatusKnown:
            return [
                known.title,
                lastSwitch(known.lastSwitch),
                schedule(known.schedule),
                lastError(known.lastError)
            ].compactMap { $0 }
        default:
            return []
        }
    }

    private func lastSwitch(_ lastSwitch: ChannelStatusLastSwitch?) -> String? {
        lastSwitch.map { text($0.on ? "share_now_on" : "share_now_off", $0.since) }
    }

    private func lastError(_ error: String?) -> String? {
        error.map { text("share_last_error", $0) }
    }

    private func schedule(_ schedule: ChannelStatusSchedule) -> String? {
        switch schedule {
        case let same as ChannelStatusScheduleSame:
            return text("share_group_same", label(same.group))
        case let other as ChannelStatusScheduleOther:
            return text("share_group_other", label(other.group))
        case let found as ChannelStatusScheduleFound:
            return text("share_group_found", label(found.group))
        case let several as ChannelStatusScheduleSeveral:
            return text("share_group_many", several.groups.map(label).joined(separator: ", "))
        default:
            return text("share_group_unknown")
        }
    }

    private func label(_ group: ChannelGroup) -> String {
        text("share_group_label", group.regionName(language: language), group.group)
    }
}
