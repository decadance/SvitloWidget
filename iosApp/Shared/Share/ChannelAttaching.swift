/// What attaching a channel to an address does, and says; `KotlinChannelAttacher` is the real one.
protocol ChannelAttaching {
    /// The result lines to show: what the channel's first read found, or why it failed.
    func attach(name: String, placeId: Int) async -> [String]
}
