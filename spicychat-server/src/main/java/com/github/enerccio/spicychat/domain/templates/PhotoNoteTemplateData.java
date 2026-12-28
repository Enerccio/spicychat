package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told with the photos she took of herself, when she sees how they came out. */
public class PhotoNoteTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_PHOTO_SEVERAL)
    private String several;

    public String getSeveral() {
        return several;
    }

    public void setSeveral(String several) {
        this.several = several;
    }
}
