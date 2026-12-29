package com.github.enerccio.spicychat.api;

import java.util.List;

/** What the calls of the application take and answer. The JSON Schemas in {@code joi-protocol/schemas/} say what each field is; the records follow them. */
public final class ApiRecords {

    private ApiRecords() {
    }

    /** {@code GET overview}: everything the first page shows. */
    public record Overview(List<GroupTile> groups, List<PersonaTile> personas, List<GroupChatTile> groupChats, List<Profile> profiles) {
    }

    public record GroupTile(String id, String name, String parent, String picture) {
    }

    public record PersonaTile(String id, String joi, String name, Integer age, String about, String now, String group, String picture, long unread) {
    }

    public record GroupChatTile(String id, String name, String group, String picture, List<String> members, long unread) {
    }

    public record Profile(String id, String name, String picture, boolean preferred) {
    }

    /** {@code POST personas/{id}/chat}. */
    public record OpenChat(String profile) {
    }

    public record Chat(String id, String kind, String title, String picture, String persona, String joi, Profile profile, List<ChatMember> members,
                       boolean images, boolean video, boolean busy, Boolean reactions, List<ChatDeed> actions) {
    }

    public record ChatDeed(String id, String name, boolean argument, List<String> arguments, String persona) {
    }

    /** {@code POST chats/{id}/act}. */
    public record Act(String action, String argument, List<String> arguments) {

        List<String> entered() {
            return arguments != null ? arguments : argument != null ? List.of(argument) : List.of();
        }
    }

    public record ChatMember(String id, String persona, String name, String picture) {
    }

    public record TalkPage(Chat chat, List<TalkEntry> entries, boolean more) {
    }

    public record TalkEntry(String id, String exchange, String kind, String name, String picture, String text, List<String> images, List<TalkFile> files,
                            String sentAt, Boolean accepted, List<TalkReaction> reactions, TalkRequest request) {

        /** One without a request. */
        public TalkEntry(String id, String exchange, String kind, String name, String picture, String text, List<String> images, List<TalkFile> files,
                         String sentAt, Boolean accepted, List<TalkReaction> reactions) {
            this(id, exchange, kind, name, picture, text, images, files, sentAt, accepted, reactions, null);
        }
    }

    public record TalkRequest(String text, String answer, String field, String action, String actionName, List<String> values) {
    }

    public record TalkReaction(String name, String emoji, boolean mine) {
    }

    /** {@code POST chats/{id}/react}. */
    public record React(String exchange, String emoji) {
    }

    public record TalkFile(String id, String name, Boolean image, String voice) {
    }

    /** {@code POST uploads}. */
    public record Uploaded(String id, String name, long size) {
    }

    public record Say(String text, List<String> images, List<String> files) {
        public List<String> imagesOrEmpty() {
            return images == null ? List.of() : images;
        }

        public List<String> filesOrEmpty() {
            return files == null ? List.of() : files;
        }
    }

    /** The answer of a call that has nothing else to say. */
    public record Ok(boolean ok) {
        public static final Ok OK = new Ok(true);
    }

    public record TakenBack(int count, String text) {
    }

    public record RollBack(String exchange) {
    }

    public record InvitationAnswer(String exchange, Boolean accepted) {
    }

    public record NextSpeaker(String member) {
    }

    public record WakeTimes(boolean on, int shortest, int longest, int quietFrom, int quietTo, int most, String zone) {
    }

    /** {@code PUT push}. */
    public record PushRegistration(String token, String key, String environment, Boolean replies, Boolean wakes) {
    }

    /** {@code GET push}. */
    public record PushState(boolean offered, boolean registered, boolean replies, boolean wakes) {
    }

    /** What a push says, encrypted with the key of the phone. */
    public record PushText(String title, String body) {
    }

    // --- the events of the streams ---

    public record Typing(String turn, String name, String picture, TalkEntry said, List<TalkEntry> more) {
    }

    public record TalkText(String turn, String delta) {
    }

    public record TalkEntries(String turn, List<TalkEntry> entries) {
    }

    public record Busy(boolean busy) {
    }

    public record TalkReactions(String entry, List<TalkReaction> reactions) {
    }

    public record TalkFailed(String message, String text) {
    }

    public record NewMessageEvent(String chat, String who, String where, boolean woke) {
    }

    public record VideoOpen(boolean aloud, String stance) {
    }

    public record VideoFace(String expression, Double weight, String eyes) {
    }

    public record VideoExpression(String expression, Double weight, Double seconds) {
    }

    public record VideoAnimation(String animation) {
    }

    public record VideoVoice(String mimeType, String data) {
    }

    public record Nothing() {
    }
}
