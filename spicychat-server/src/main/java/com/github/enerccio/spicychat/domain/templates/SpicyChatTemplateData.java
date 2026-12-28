package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.ChatTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** The data of a persona's system prompt: the core's and what this application adds. A blank value leaves its section out. */
public class SpicyChatTemplateData extends ChatTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_ABOUT)
    private String about;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_YEARS)
    private String years;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_LOOKS)
    private String looks;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_BACKSTORY)
    private String backstory;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_EXAMPLES)
    private String examples;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_WORLD)
    private String world;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_LORE)
    private String lore;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_MEDIUM)
    private String medium;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_VIDEO_CHAT)
    private boolean videoChat;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_FILES)
    private boolean files;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_CHAT)
    private String groupChat;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_COMPANY)
    private String company;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_ELSEWHERE)
    private String elsewhere;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_MADE_UP)
    private String madeUp;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_MAKES_UP)
    private boolean makesUp;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_REQUESTS)
    private boolean requests;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_NAMES)
    private String names;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_CATEGORIES)
    private String categories;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_SCHEDULED)
    private boolean scheduled;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_WEEK)
    private String week;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_REAL_TIME)
    private boolean realTime;

    public boolean isScheduled() {
        return scheduled;
    }

    public void setScheduled(boolean scheduled) {
        this.scheduled = scheduled;
    }

    public String getWeek() {
        return week;
    }

    public void setWeek(String week) {
        this.week = week;
    }

    public boolean isRealTime() {
        return realTime;
    }

    public void setRealTime(boolean realTime) {
        this.realTime = realTime;
    }

    public String getCategories() {
        return categories;
    }

    public void setCategories(String categories) {
        this.categories = categories;
    }

    public String getNames() {
        return names;
    }

    public void setNames(String names) {
        this.names = names;
    }

    public String getMadeUp() {
        return madeUp;
    }

    public void setMadeUp(String madeUp) {
        this.madeUp = madeUp;
    }

    public boolean isMakesUp() {
        return makesUp;
    }

    public void setMakesUp(boolean makesUp) {
        this.makesUp = makesUp;
    }

    public boolean isRequests() {
        return requests;
    }

    public void setRequests(boolean requests) {
        this.requests = requests;
    }

    public String getAbout() {
        return about;
    }

    public void setAbout(String about) {
        this.about = about;
    }

    public String getYears() {
        return years;
    }

    public void setYears(String years) {
        this.years = years;
    }

    public String getLooks() {
        return looks;
    }

    public void setLooks(String looks) {
        this.looks = looks;
    }

    public String getBackstory() {
        return backstory;
    }

    public void setBackstory(String backstory) {
        this.backstory = backstory;
    }

    public String getExamples() {
        return examples;
    }

    public void setExamples(String examples) {
        this.examples = examples;
    }

    public String getWorld() {
        return world;
    }

    public void setWorld(String world) {
        this.world = world;
    }

    public String getLore() {
        return lore;
    }

    public void setLore(String lore) {
        this.lore = lore;
    }

    public String getGroupChat() {
        return groupChat;
    }

    public void setGroupChat(String groupChat) {
        this.groupChat = groupChat;
    }

    public String getCompany() {
        return company;
    }

    public void setCompany(String company) {
        this.company = company;
    }

    public String getElsewhere() {
        return elsewhere;
    }

    public void setElsewhere(String elsewhere) {
        this.elsewhere = elsewhere;
    }

    public boolean isVideoChat() {
        return videoChat;
    }

    public void setVideoChat(boolean videoChat) {
        this.videoChat = videoChat;
    }

    public boolean isFiles() {
        return files;
    }

    public void setFiles(boolean files) {
        this.files = files;
    }

    public String getMedium() {
        return medium;
    }

    public void setMedium(String medium) {
        this.medium = medium;
    }
}
