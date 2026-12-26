package com.github.enerccio.spicychat.ui;

import com.vaadin.flow.component.Component;

/** The JavaScript the application's pages run in the browser. Every method wraps one script. */
public final class SpicyJavascriptLibrary {

    private SpicyJavascriptLibrary() {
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
