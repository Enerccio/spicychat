package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.Categories;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** What the categories of a persona's world are filled with in one chat. Hidden when there are none. A change is stored as it is made. */
@Configurable(preConstruction = true)
public class CategoryValuesField extends Div {

    @Autowired
    private Localization loc;
    @Autowired
    private Categories categories;

    public CategoryValuesField(Joi joi, Conversation conversation) throws Exception {
        List<Categories.Filled> all = categories.filled(joi, conversation);
        setVisible(!all.isEmpty());
        Span hint = new Span(loc.getValue(S_L.HELP_CATEGORY_VALUES));
        hint.addClassName(CssStyles.HINT_TEXT);
        add(hint);
        for (Categories.Filled one : all) {
            TextField field = new TextField(one.name());
            field.setWidthFull();
            field.setMaxLength(Categories.LONGEST);
            field.setClearButtonVisible(true);
            field.setPlaceholder(loc.getValue(S_L.HINT_CATEGORY_OPEN));
            field.setTooltipText(StringUtils.trimToNull(one.about()));
            field.setValue(StringUtils.defaultString(one.text()));
            field.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    try {
                        categories.change(conversation, one.name(), e.getValue());
                    } catch (Exception ex) {
                        UIUtils.internalServerError(loc, ex);
                    }
                }
            });
            add(field);
        }
        setWidthFull();
    }
}
