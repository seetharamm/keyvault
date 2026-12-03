package com.keyvault;

/** Plain launcher so the app starts from the classpath without module flags. */
public final class Main {
    private Main() {}

    public static void main(String[] args) {
        javafx.application.Application.launch(com.keyvault.ui.App.class, args);
    }
}
