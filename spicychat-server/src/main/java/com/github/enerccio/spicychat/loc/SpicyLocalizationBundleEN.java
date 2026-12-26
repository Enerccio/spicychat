package com.github.enerccio.spicychat.loc;

import com.github.enerccio.llm.commons.loc.Language;
import com.github.enerccio.llm.commons.loc.TextBundleBase;

/** The application's texts in English, the default language: every key of {@link S_L} has one here. */
public class SpicyLocalizationBundleEN extends TextBundleBase<S_L> {

    public SpicyLocalizationBundleEN() {
        super(S_L.class);
    }

    @Override
    public Language getLanguage() {
        return Language.EN;
    }

    @Override
    protected void loadMessages() {
        // --- LABEL ---
        setValue(S_L.LABEL_PERSONAS_NOW, "What the personas do now");
        setValue(S_L.LABEL_GROUP_LOCATION, "Location");
        setValue(S_L.LABEL_GROUP_LORE, "Lore");
        setValue(S_L.LABEL_GROUP_PERIOD, "Period and calendar");
        setValue(S_L.LABEL_GROUP_RELATIONSHIPS, "Relationships");
        setValue(S_L.LABEL_GROUP_RULES, "Rules");
        setValue(S_L.LABEL_GROUP_SETTING, "World");
        setValue(S_L.LABEL_GROUP_TONE, "Tone");
        setValue(S_L.LABEL_PROMPT_FIRST_MESSAGE, "Note before a first message");
        setValue(S_L.LABEL_PROMPT_GROUP_TURN, "Group chat: what a persona is told");
        setValue(S_L.LABEL_PROMPT_GROUP_NOTE, "Group chat: who comes and goes");
        setValue(S_L.LABEL_PROMPT_GROUP_DIRECTOR, "Group chat: who speaks next");
        setValue(S_L.LABEL_PROMPT_WAKE, "Writing on their own");
        setValue(S_L.LABEL_PROMPT_OTHER_CHAT, "What is known from another chat");
        setValue(S_L.LABEL_PROMPT_WIZARD_DRAFT, "Persona wizard: the whole draft");
        setValue(S_L.LABEL_PROMPT_WIZARD_FIELD, "Persona wizard: one field");
        setValue(S_L.LABEL_PROMPT_WIZARD_QUESTIONS, "Persona wizard: questions");
        setValue(S_L.LABEL_PROMPT_WIZARD_SYSTEM, "Persona wizard: system prompt");
        setValue(S_L.LABEL_ABOUT, "About");
        setValue(S_L.LABEL_ADD_PROPERTY, "Add a property");
        setValue(S_L.LABEL_AGE, "Age");
        setValue(S_L.LABEL_ASK_ME, "Ask me questions");
        setValue(S_L.LABEL_BACKSTORY, "Backstory");
        setValue(S_L.LABEL_BUILT_IN, "built-in");
        setValue(S_L.LABEL_CARD, "Persona");
        setValue(S_L.LABEL_CHATS, "Personas");
        setValue(S_L.LABEL_CHAT_AS, "Chat as %s");
        setValue(S_L.LABEL_CHAT_SIDE, "Persona, memories, summaries and files");
        setValue(S_L.LABEL_CONTINUE_DRAFT, "Continue a draft");
        setValue(S_L.LABEL_CREATE_PERSONA, "Create persona");
        setValue(S_L.LABEL_DELETE_GROUP, "Delete group");
        setValue(S_L.LABEL_DELETE_GROUP_CONTENT, "Delete the personas and groups in it too");
        setValue(S_L.LABEL_DISCARD_DRAFT, "Discard the draft");
        setValue(S_L.LABEL_DRAFT, "Draft");
        setValue(S_L.LABEL_DUPLICATE, "Duplicate");
        setValue(S_L.LABEL_EARLIER, "Move one place earlier");
        setValue(S_L.LABEL_EXAMPLES, "Example lines");
        setValue(S_L.LABEL_FIRST_MESSAGE, "First message");
        setValue(S_L.LABEL_GROUP, "Group");
        setValue(S_L.LABEL_IDEA, "Your idea");
        setValue(S_L.LABEL_KEEP_DRAFT, "Keep the draft for later");
        setValue(S_L.LABEL_LATER, "Move one place later");
        setValue(S_L.LABEL_LOCK_FIELD, "Lock: the model leaves it as it is");
        setValue(S_L.LABEL_LOOKS, "Appearance");
        setValue(S_L.LABEL_MOVE_GROUP_CONTENT_UP, "Move what is in it one level up");
        setValue(S_L.LABEL_MOVE_INTO, "Into");
        setValue(S_L.LABEL_MOVE_TITLE, "Move %s");
        setValue(S_L.LABEL_NEW_GROUP, "New group");
        setValue(S_L.LABEL_NEW_PERSONA, "New persona");
        setValue(S_L.LABEL_NEW_PROFILE, "New profile");
        setValue(S_L.LABEL_NEW_TEMPLATE, "New template");
        setValue(S_L.LABEL_PERSONAS, "All personas");
        setValue(S_L.LABEL_PERSONA_WIZARD, "Persona wizard");
        setValue(S_L.LABEL_PICTURE_FROM_MODEL, "From the 3D model");
        setValue(S_L.LABEL_PREFERRED_PROFILE, "Used for new chats");
        setValue(S_L.LABEL_PREFER_PROFILE, "Use for new chats");
        setValue(S_L.LABEL_PROFILE, "Profile");
        setValue(S_L.LABEL_PROFILES, "Profiles");
        setValue(S_L.LABEL_PRONOUNS, "Pronouns");
        setValue(S_L.LABEL_PROPERTY_TEXT, "Text");
        setValue(S_L.LABEL_RELATION, "Who they are to you");
        setValue(S_L.LABEL_REWORK_PERSONA, "Rework with the wizard");
        setValue(S_L.LABEL_REWORK_TITLE, "Rework %s");
        setValue(S_L.LABEL_REWRITE_FIELD, "Write this again");
        setValue(S_L.LABEL_REWRITE_TITLE, "Write again: %s");
        setValue(S_L.LABEL_ATTACH_FILE, "Attach files");
        setValue(S_L.LABEL_DECLINE, "No");
        setValue(S_L.LABEL_EDIT_GROUP_CHAT, "Edit the group chat");
        setValue(S_L.LABEL_FILE_GONE, "The file is no longer there");
        setValue(S_L.LABEL_GROUP_SIDE, "Who is in the group chat");
        setValue(S_L.LABEL_GROUP_MODEL, "Model of this chat");
        setValue(S_L.LABEL_GROUP_PERSONAS, "Who is in it");
        setValue(S_L.LABEL_LET_IN, "Let in");
        setValue(S_L.LABEL_LET_SOMEONE_IN, "Let someone in");
        setValue(S_L.LABEL_LET_SPEAK, "Let speak");
        setValue(S_L.LABEL_LET_THEM_TALK, "Let them talk");
        setValue(S_L.LABEL_MOST_LINES, "Lines in a row");
        setValue(S_L.LABEL_NEW_GROUP_CHAT, "New group chat");
        setValue(S_L.LABEL_OWN_MODEL, "Each persona's own");
        setValue(S_L.MSG_FILE_FAILED, "The file cannot be sent: %s");
        setValue(S_L.MSG_FILES_FULL, "At most %d files go with a message");
        setValue(S_L.LABEL_ROLL_BACK, "Roll back to here");
        setValue(S_L.LABEL_SEARCH_PERSONAS, "Search groups and personas");
        setValue(S_L.LABEL_SEND_OUT, "Send out");
        setValue(S_L.LABEL_SPEAKER_DIRECTOR, "The model decides");
        setValue(S_L.LABEL_SPEAKER_RULES, "By rules");
        setValue(S_L.LABEL_TAKE_WORLD_TIME, "Count the days of the story as there");
        setValue(S_L.LABEL_TALKATIVENESS, "Talkativeness");
        setValue(S_L.LABEL_TALK_1, "Hardly ever speaks up");
        setValue(S_L.LABEL_TALK_2, "Quiet");
        setValue(S_L.LABEL_TALK_3, "Average");
        setValue(S_L.LABEL_TALK_4, "Talkative");
        setValue(S_L.LABEL_TALK_5, "Always has something to say");
        setValue(S_L.LABEL_TOP, "All");
        setValue(S_L.LABEL_UNDO_EXCHANGE, "Undo the last exchange");
        setValue(S_L.LABEL_UNLOCK_FIELD, "Unlock");
        setValue(S_L.LABEL_UNREAD, "Replies you have not seen");
        setValue(S_L.LABEL_UPLOAD_PICTURE, "Upload a picture");
        setValue(S_L.LABEL_WHAT_IS_KNOWN, "What this persona knows");
        setValue(S_L.LABEL_WHO_SPEAKS, "Who speaks next");
        setValue(S_L.LABEL_PUSH, "Push notifications to phones");
        setValue(S_L.HELP_PUSH, "For the iOS app: the key of an Apple developer team for the Apple Push Notifications service. The app has to be signed by the same team.");
        setValue(S_L.LABEL_PUSH_TEAM, "Team ID");
        setValue(S_L.LABEL_PUSH_KEY_ID, "Key ID");
        setValue(S_L.LABEL_PUSH_TOPIC, "Bundle ID of the app");
        setValue(S_L.LABEL_PUSH_KEY, "Key (the text of the .p8 file)");
        setValue(S_L.HELP_PUSH_KEY, "-----BEGIN PRIVATE KEY-----");
        setValue(S_L.HELP_PUSH_KEY_KEPT, "A key is stored. Enter another one to replace it.");
        setValue(S_L.LABEL_VIDEO, "Video chat");
        setValue(S_L.LABEL_VIDEO_OFF, "End the video chat");
        setValue(S_L.LABEL_SOUND_ON, "Turn the sound on");
        setValue(S_L.LABEL_SOUND_OFF, "Turn the sound off");
        setValue(S_L.LABEL_WAKES, "Writing on their own");
        setValue(S_L.LABEL_WAKES_ON, "Writes on their own from time to time");
        setValue(S_L.LABEL_WAKES_ON_GROUP, "The personas write on their own from time to time");
        setValue(S_L.LABEL_WAKES_ARE_ON, "Writing on their own: on");
        setValue(S_L.LABEL_WAKES_ARE_OFF, "Writing on their own: off");
        setValue(S_L.LABEL_WAKE_SHORTEST, "Shortest wait (hours)");
        setValue(S_L.LABEL_WAKE_LONGEST, "Longest wait (hours)");
        setValue(S_L.LABEL_QUIET_FROM, "Quiet from");
        setValue(S_L.LABEL_QUIET_TO, "Quiet until");
        setValue(S_L.LABEL_WAKE_MOST, "Most without an answer");
        setValue(S_L.LABEL_NOTIFICATIONS, "Notifications");
        setValue(S_L.LABEL_NOTICE_WOKE, "A persona writes on their own");
        setValue(S_L.LABEL_NOTICE_REPLY, "A persona answers");
        setValue(S_L.LABEL_WISH, "What should be different? (may be empty)");
        setValue(S_L.LABEL_WIZARD_NAME, "Name");
        setValue(S_L.LABEL_WIZARD_TEMPLATE, "Kind of persona");
        setValue(S_L.LABEL_WIZARD_TEMPLATES, "Wizard templates");
        setValue(S_L.LABEL_WRITE_DRAFT, "Write the draft");
        setValue(S_L.LABEL_YOU_DECIDE, "You decide");

        // --- DESC ---
        setValue(S_L.DESC_GROUP_CHAT, "The name of the group chat; empty in a private chat.");
        setValue(S_L.DESC_GROUP_INVITES, "The name of the persona someone asked to let in, else empty.");
        setValue(S_L.DESC_GROUP_JOINED, "Set when someone came into the group chat.");
        setValue(S_L.DESC_GROUP_LEFT, "Set when someone left the group chat.");
        setValue(S_L.DESC_GROUP_LINES, "What was said, a line each with the name before it; empty when nothing was.");
        setValue(S_L.DESC_GROUP_MUST, "Set when someone has to speak, because the user just did.");
        setValue(S_L.DESC_GROUP_PEOPLE, "Those who can speak next, a line each with who they are.");
        setValue(S_L.DESC_GROUP_REASON, "Why someone left, empty when it was not said.");
        setValue(S_L.DESC_GROUP_SELF, "Set when it is about the persona who reads it.");
        setValue(S_L.DESC_GROUP_WHO, "The name of who the note is about.");
        setValue(S_L.DESC_GROUP_WAKE, "What someone is told who writes on their own (the template Writing on their own), else empty.");
        setValue(S_L.DESC_WAKE_PASSED, "How long ago the last message was, such as about 3 hours; empty when there is none.");
        setValue(S_L.DESC_WAKE_WAITING, "Set when the user has not answered the last message a persona wrote on their own.");
        setValue(S_L.DESC_OTHER_GROUP, "The name of the group chat it is from; empty for the private chat.");
        setValue(S_L.DESC_OTHER_MESSAGES, "The newest messages of the other chat, word for word.");
        setValue(S_L.DESC_OTHER_SUMMARIES, "The summaries of the other chat.");
        setValue(S_L.DESC_TEMPLATE_ABOUT, "Who the persona is and how she talks, from her card.");
        setValue(S_L.DESC_TEMPLATE_BACKSTORY, "The persona's past, from her card.");
        setValue(S_L.DESC_TEMPLATE_COMPANY, "In a group chat the other personas who are or were in it, a line each; else empty.");
        setValue(S_L.DESC_TEMPLATE_ELSEWHERE, "What the persona knows from her other chats with the same profile.");
        setValue(S_L.DESC_TEMPLATE_EXAMPLES, "Lines as the persona would say them, from her card.");
        setValue(S_L.DESC_TEMPLATE_LOOKS, "How the persona looks, from her card; empty when she has a 3D body.");
        setValue(S_L.DESC_TEMPLATE_LORE, "The lore of the groups, the outermost first.");
        setValue(S_L.DESC_TEMPLATE_WORLD, "The properties of the group and the groups above it, a line each.");
        setValue(S_L.DESC_TEMPLATE_YEARS, "The age of the persona, empty when it is not given.");
        setValue(S_L.DESC_WIZARD_ANSWERS, "The questions asked so far with their answers.");
        setValue(S_L.DESC_WIZARD_DRAFT, "The fields written so far.");
        setValue(S_L.DESC_WIZARD_FIELD, "The name of the field to write again.");
        setValue(S_L.DESC_WIZARD_GIVEN, "What the user gave at the start: the idea, the name, the age, the relation, the tone.");
        setValue(S_L.DESC_WIZARD_KIND, "The template the user chose: what kind of persona to make.");
        setValue(S_L.DESC_WIZARD_LOCKED, "The names of the fields the user locked.");
        setValue(S_L.DESC_WIZARD_OTHERS, "The names and short descriptions of the personas in the same world.");
        setValue(S_L.DESC_WIZARD_WISH, "What the user wishes for the field.");

        // --- ERROR ---
        setValue(S_L.ERROR_AGE, "The age is 18 or more.");
        setValue(S_L.ERROR_GROUP_GONE, "The group is not there any more.");
        setValue(S_L.ERROR_NAME_MISSING, "Give a name.");
        setValue(S_L.ERROR_NOBODY_CHOSEN, "Choose at least one persona");
        setValue(S_L.ERROR_TALKATIVENESS, "A number from 1 to 5.");
        setValue(S_L.ERROR_WAKES_EMPTY, "Fill in all fields.");

        // --- HELP ---
        setValue(S_L.HELP_ABOUT, "Character, way of speaking, wishes and faults. The start of it is shown in the overview.");
        setValue(S_L.HELP_AGE, "18 or more. May be empty.");
        setValue(S_L.HELP_CARD, "Write {{char}} for the persona and {{user}} for yourself; the names are put in. Changes are saved as you make them.");
        setValue(S_L.HELP_DRAFT, "The draft. Edit anything, lock what should stay, and have the model write a field again. {{char}} and {{user}} stand for the names.");
        setValue(S_L.HELP_EXAMPLES, "A few lines as the persona would say them, one below the other.");
        setValue(S_L.HELP_FIRST_MESSAGE, "The message a new chat begins with. Empty: you begin.");
        setValue(S_L.HELP_GROUP, "What you write here is known to every persona in the group and in the groups inside it. A property that is empty is taken from the group above.");
        setValue(S_L.HELP_GROUP_CHAT_PROFILE, "Who you are in this chat. It stays so.");
        setValue(S_L.HELP_GROUP_MODEL, "Without thinking the personas answer several times faster. Copy your model in the settings, turn thinking off in the copy, and choose it here.");
        setValue(S_L.HELP_GROUP_LORE, "Facts of this world that the personas know.");
        setValue(S_L.HELP_GROUP_LORE_ADDS, "Added to the lore of the groups above.");
        setValue(S_L.HELP_LOOKS, "Not told to the persona while they have a 3D model, whose looks are used.");
        setValue(S_L.HELP_MOST_LINES, "How many lines the personas say between two of yours, from 1 to 20.");
        setValue(S_L.HELP_PROFILES, "Who you are in a chat. A persona has a chat of its own with each profile and does not know that they are the same person.");
        setValue(S_L.HELP_PROFILE_DESCRIPTION, "What the personas know about you.");
        setValue(S_L.HELP_PROFILE_NAME, "What the personas call you.");
        setValue(S_L.HELP_TAKE_WORLD_TIME, "Off, the story of this persona keeps its own day count. On, it counts from the start of the group it goes into.");
        setValue(S_L.HELP_TAKE_WORLD_TIME_GROUP, "Off, the stories in the group keep their own day count. On, they count from the start of the group it goes into.");
        setValue(S_L.HELP_TALKATIVENESS, "How often the persona speaks up in a group chat.");
        setValue(S_L.HELP_WHO_SPEAKS, "Whoever is addressed always speaks first. By rules, the others come by how talkative they are and how long they were silent. The model reads the last lines and decides, which takes a short request before each line.");
        setValue(S_L.HELP_WAKE_WAIT, "A random time between the two, from your last message or theirs.");
        setValue(S_L.HELP_QUIET, "Nobody writes on their own then. The same time twice: no quiet hours.");
        setValue(S_L.HELP_WAKE_MOST, "After as many they wait until you write.");
        setValue(S_L.HELP_WIZARD_TEMPLATES, "What the persona wizard is told to make. Duplicate a built-in template to change it.");

        // --- MSG ---
        setValue(S_L.MSG_CONFIRM_DELETE_GROUP, "Delete the group %s?");
        setValue(S_L.MSG_CONFIRM_DELETE_GROUP_CHAT, "Delete the group chat %s? The personas forget what was said in it, but keep what they wrote down as memories.");
        setValue(S_L.MSG_CONFIRM_DELETE_GROUP_CONTENT, "Delete the group with everything in it? Personas: %d, group chats: %d, groups: %d. Their chats and memories are deleted too.");
        setValue(S_L.MSG_CONFIRM_DELETE_PERSONA, "Delete %s, with all chats and memories?");
        setValue(S_L.MSG_CONFIRM_DELETE_PROFILE, "Delete this profile, with all its chats, the files in them and what the personas remember of it?");
        setValue(S_L.MSG_CONFIRM_DISCARD_DRAFT, "Discard this draft?");
        setValue(S_L.MSG_CONFIRM_ROLL_BACK, "Take back everything after this message? Exchanges: %d. The persona forgets them, with the memories, summaries and files that came with them.");
        setValue(S_L.MSG_CONFIRM_ROLL_BACK_LINES, "Take back everything after this line? Lines: %d. Nobody will remember it.");
        setValue(S_L.MSG_COPY_OF, "Copy of %s");
        setValue(S_L.MSG_DECLINED, "You said no.");
        setValue(S_L.MSG_GROUP_CONTENT, "%s has something in it. Personas: %d, group chats: %d, groups: %d.");
        setValue(S_L.MSG_GROUP_COUNT, "Personas: %d · Group chats: %d · Groups: %d");
        setValue(S_L.MSG_INHERITED_FROM, "From %s");
        setValue(S_L.MSG_INVITES, "%s would like to let %s in.");
        setValue(S_L.MSG_JOINED, "%s joined");
        setValue(S_L.MSG_LEFT, "%s left");
        setValue(S_L.MSG_LEFT_BECAUSE, "%s left: %s");
        setValue(S_L.MSG_NOBODY_ELSE, "All your personas are here already.");
        setValue(S_L.MSG_NOTHING_AFTER, "This is the last message.");
        setValue(S_L.MSG_NOTHING_FOUND, "Nothing found.");
        setValue(S_L.MSG_NOTHING_HERE, "Nothing here yet. Make a persona with the wizard, or start with a group for a world they share.");
        setValue(S_L.MSG_NOTHING_TO_UNDO, "There is nothing to undo.");
        setValue(S_L.MSG_NO_MODEL_PICTURE, "There is no picture of a 3D model.");
        setValue(S_L.MSG_PICTURE_FAILED, "The picture could not be used: %s");
        setValue(S_L.MSG_STAYS_SILENT, "%s says nothing");
        setValue(S_L.MSG_STILL_ANSWERING, "Wait for the reply, or stop it first.");
        setValue(S_L.MSG_BODY_LOADS, "Loading the body…");
        setValue(S_L.MSG_NO_BODY, "No body to show now.");
        setValue(S_L.MSG_TYPING, "Typing…");
        setValue(S_L.MSG_WIZARD_FAILED, "The model gave no usable answer: %s");
        setValue(S_L.MSG_WIZARD_NO_MODEL, "There is no chat model yet. Choose one in User Settings.");
        setValue(S_L.MSG_WIZARD_THINKING, "Thinking…");

        // --- PLACEHOLDER ---
        setValue(S_L.PLACEHOLDER_ANSWER, "Your answer");
        setValue(S_L.PLACEHOLDER_IDEA, "A lighthouse keeper who collects storms and does not trust visitors…");
        setValue(S_L.PLACEHOLDER_MESSAGE, "Message %s");
    }
}
