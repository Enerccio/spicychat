package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.spicychat.domain.templates.CardTextTemplateData;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/** The texts the user wrote about a persona: they may use {@code {{char}}} and {@code {{user}}}. */
public class CardTexts {

    private static final Logger log = LoggerFactory.getLogger(CardTexts.class);

    @Autowired
    private TemplateService templateService;
    @Autowired
    private JoiService joiService;

    /** The text with the names in it, null when it is blank. One that is no valid template is used as it is. */
    public String render(String text, Joi joi, String userName) throws Exception {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        String stripped = text.strip();
        if (!stripped.contains("{{")) {
            return stripped;
        }
        CardTextTemplateData data = new CardTextTemplateData();
        data.names(joiService.name(joi), userName);
        try {
            return StringUtils.trimToNull(templateService.processTemplate(stripped, "persona text", data));
        } catch (Exception e) {
            log.debug("A text of a persona is no valid template: {}", e.getMessage());
            return stripped;
        }
    }
}
