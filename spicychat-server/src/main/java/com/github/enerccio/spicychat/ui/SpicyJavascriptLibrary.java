package com.github.enerccio.spicychat.ui;

import com.vaadin.flow.component.Component;

/** The JavaScript the application's pages run in the browser. Every method wraps one script. */
public final class SpicyJavascriptLibrary {

    private SpicyJavascriptLibrary() {
    }

    /** The component has the class while it is at most so wide. To be called at every attach. */
    public static void watchWidth(Component component, String className, int rem) {
        component.getElement().executeJs("""
                if (this._watchedWidth) { this._watchedWidth.disconnect(); }
                const fit = () => {
                    if (this.clientWidth > 0) {
                        this.classList.toggle($0, this.clientWidth <= $1 * parseFloat(getComputedStyle(document.documentElement).fontSize));
                    }
                };
                this._watchedWidth = new ResizeObserver(fit);
                this._watchedWidth.observe(this);
                fit();
                """, className, rem);
    }

    /**
     * The scrolled element stays at its end when its content grows or it gets smaller itself (the keyboard of a phone), while it is stuck there: until the
     * user scrolls up, see {@code JavascriptLibrary.scrollToBottomAfterLayout}. To be called at every attach.
     */
    public static void stayAtEnd(Component scrolled, Component content) {
        scrolled.getElement().executeJs("""
                if (this._staysAtEnd) { this._staysAtEnd.disconnect(); }
                this._staysAtEnd = new ResizeObserver(() => {
                    if (this._stick && this.clientHeight > 0) {
                        this.scrollTop = this.scrollHeight;
                        this._lastTop = this.scrollTop;
                    }
                });
                this._staysAtEnd.observe(this);
                this._staysAtEnd.observe($0);
                """, content.getElement());
    }

    /**
     * Pictures pasted in the dialog the field is in go to its upload, as if they were chosen. With several such fields it is the one with the focus, else
     * the one under the pointer, else the first. A paste of text is left alone. To be called at every attach of the field.
     */
    public static void pastePictures(Component field, Component upload) {
        field.getElement().executeJs("""
                const field = this, upload = $0, mark = 'spicyPastesPictures';
                if (field[mark]) { document.removeEventListener('paste', field[mark]); }
                field[mark] = e => {
                    if (!field.isConnected) { document.removeEventListener('paste', field[mark]); return; }
                    const images = Array.from((e.clipboardData && e.clipboardData.files) || []).filter(f => f.type && f.type.startsWith('image/'));
                    if (images.length === 0 || e.defaultPrevented) { return; }
                    const shown = Array.from(document.querySelectorAll('.spicy-pastes-pictures')).filter(f => f.getClientRects().length > 0);
                    const dialog = f => f.closest('vaadin-dialog, vaadin-dialog-overlay');
                    const last = shown.length > 0 ? dialog(shown[shown.length - 1]) : null;
                    const there = shown.filter(f => dialog(f) === last);
                    const chosen = there.find(f => f.contains(document.activeElement)) || there.find(f => f.matches(':hover')) || there[0];
                    if (chosen === field) {
                        e.preventDefault();
                        upload.uploadFiles(field.hasAttribute('data-one-picture') ? images.slice(0, 1) : images);
                    }
                };
                document.addEventListener('paste', field[mark]);
                """, upload.getElement());
    }
}
