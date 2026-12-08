package com.ercanbeyen.bankingapplication.util;

import com.ercanbeyen.bankingapplication.constant.enums.UserType;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.exception.BadRequestException;
import lombok.experimental.UtilityClass;

import java.util.Optional;

@UtilityClass
public class EmailUtil {
    private final String BANK_EMAIL_DOMAIN = "bank.com";
    private final String WELCOME_MESSAGE = "Welcome to the bank! &#x1F44B";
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

    public String getWelcomeContent(String fullName) {
        return constructContent(
                fullName,
                WELCOME_MESSAGE,
                null
        );
    }

    public void checkEmail(String email, UserType userType) {
        boolean isEmailInBankDomain = isEmailInBankDomain(email);
        boolean isEmailValid = (userType == UserType.STAFF) == isEmailInBankDomain;

        if (!isEmailValid) {
            throw new BadRequestException(ResponseMessage.INVALID_EMAIL);
        }
    }

    public boolean isEmailInBankDomain(String email) {
        String[] emailFields = email.split("@");
        String domain = emailFields[1];
        return domain.equals(BANK_EMAIL_DOMAIN);
    }
}
