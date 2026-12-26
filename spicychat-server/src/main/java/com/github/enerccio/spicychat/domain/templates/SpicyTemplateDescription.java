package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.llm.commons.domain.traits.TemplateDescriptionSource;
import com.github.enerccio.spicychat.loc.S_L;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The description of a variable of a template of this application, shown in the hints next to a prompt field (see {@link TemplateDescriptionSource}). */
@TemplateDescriptionSource
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface SpicyTemplateDescription {

    S_L loc();
}
