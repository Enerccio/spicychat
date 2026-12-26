package com.github.enerccio.spicychat.ui.main;

import com.github.enerccio.joi.api.JoiApiServlet;
import com.github.enerccio.llm.commons.ui.main.OAuthServlet;
import com.github.enerccio.llm.commons.bound.SessionCookie;
import com.github.enerccio.llm.commons.bound.SessionTrackingListener;
import com.github.enerccio.llm.commons.ui.main.HealthServlet;
import com.github.enerccio.llm.commons.utils.BuildInfo;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import org.jspecify.annotations.NonNull;
import org.springframework.web.WebApplicationInitializer;
import org.springframework.web.context.ContextLoaderListener;
import org.springframework.web.context.request.RequestContextListener;
import org.springframework.web.context.support.XmlWebApplicationContext;

/**
 * Starts the Spring context of the application from its XML ({@code META-INF/spring/application-config.xml}) when the
 * servlet container starts the WAR; there is no web.xml. The Vaadin servlet is {@link SpicyChatServlet}.
 */
public class SpicyChatApplicationInitializer implements WebApplicationInitializer {

    /** The default name of the session cookie. */
    static final String SESSION_COOKIE = "SPICYCHATSESSIONID";

    /**
     * The name of the session cookie: {@code spicychat.session-cookie} (a {@code -D} property) or {@code SPICYCHAT_SESSION_COOKIE}, else
     * {@value #SESSION_COOKIE}. The platform reads the same setting ({@code SessionCookie.setting()}).
     */
    static String sessionCookieName() {
        String name = System.getProperty("spicychat.session-cookie");
        if (name == null || name.isBlank()) {
            name = System.getenv("SPICYCHAT_SESSION_COOKIE");
        }
        return name == null || name.isBlank() ? SESSION_COOKIE : name.trim();
    }

    @Override
    public void onStartup(@NonNull ServletContext servletContext) throws ServletException {
        System.setProperty("vaadin.copilot.enable", "false");
        // the name and version the login, the footer and the API show, and a session cookie that is not another application's JSESSIONID
        // (cookies are scoped to the host, not to the port: two applications on one host replace each other's session)
        BuildInfo.install(BuildInfo.load("SpicyChat", BuildInfo.BUILD_INFO, "spicychat", BuildInfo.GIT_INFO, SpicyChatApplicationInitializer.class.getClassLoader()));
        SessionCookie.configure(servletContext, sessionCookieName());
        XmlWebApplicationContext rootContext = new XmlWebApplicationContext();
        rootContext.setConfigLocations("/WEB-INF/classes/META-INF/spring/application-config.xml");

        servletContext.addListener(new ContextLoaderListener(rootContext));
        servletContext.addListener(new RequestContextListener());
        servletContext.addListener(new SessionTrackingListener(rootContext));
        servletContext.addServlet("HealthServlet", new HealthServlet()).addMapping(HealthServlet.PATH);
        // the core's API; prefix mappings win over the /* of the Vaadin servlet
        servletContext.addServlet("JoiApiServlet", new JoiApiServlet()).addMapping("/api/*");
        // the login of clients (the platform's): OAuth device login, refresh, the token of the local socket
        servletContext.addServlet("OAuthServlet", new OAuthServlet()).addMapping(OAuthServlet.PATHS);
    }
}
