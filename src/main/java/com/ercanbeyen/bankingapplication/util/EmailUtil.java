package com.ercanbeyen.bankingapplication.util;

import lombok.experimental.UtilityClass;

import java.util.Optional;

@UtilityClass
public class EmailUtil {
    private final String FOOTER = """
            <br><br>
            <footer>
                Have a nice day,
                <br>Online Bank
            </footer>
            """;

    public String constructContent(String fullName, String body, String footer) {
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append("<p>Hello");

        Optional.ofNullable(fullName).ifPresent(_ -> {
            stringBuilder.append(" ");
            stringBuilder.append(fullName);
        });

        stringBuilder.append(",<br><br>");
        stringBuilder.append(body);
        stringBuilder.append("</p>");

        Optional.ofNullable(footer).ifPresentOrElse(stringBuilder::append, () -> stringBuilder.append(FOOTER));

        return stringBuilder.toString();
    }
}
