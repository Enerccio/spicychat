package com.github.enerccio.spicychat.ui.main;

import com.vaadin.flow.component.dependency.CssImport;
import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.BodySize;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.page.ColorScheme.Value;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.theme.lumo.Lumo;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * The page around every view: server push, Lumo in the dark scheme, the core's stylesheet, then the application's. Both are named here, not one
 * imported by the other: the development bundle is built again only when a file that is named by an annotation changes.
 */
@Push
@StyleSheet(Lumo.STYLESHEET)
@ColorScheme(Value.DARK)
@BodySize(height = "100vh", width = "100vw")
@CssImport("./styles/joi-styles.css")
@CssImport("./styles/spicychat-styles.css")
@Configurable(preConstruction = true)
public class SpicyChatAppShell implements AppShellConfigurator {

    @Override
    public void configurePage(AppShellSettings settings) {
        settings.setPageTitle("SpicyChat");
        settings.addFavIcon("icon", "icons/spicychat.svg", "any");
    }
}
