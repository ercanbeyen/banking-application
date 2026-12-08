package com.ercanbeyen.bankingapplication.service.impl;

import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.util.EmailUtil;
import com.ercanbeyen.bankingapplication.exception.InternalServerErrorException;
import com.ercanbeyen.bankingapplication.service.EmailService;
import com.ercanbeyen.bankingapplication.util.LoggingUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.Function;

@Slf4j
@RequiredArgsConstructor
@Service
public class EmailServiceImpl implements EmailService {
    @Value("${email.from}")
    private String oneWayFrom;
    private final JavaMailSender mailSender;

    @Async
    @Override
    public void sendEmail(String from, String to, String subject, String content) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        executeMailSender(getFrom.apply(from), to, subject, content, null);
    }

    @Async
    @Override
    public void sendEmail(String from, String to, String subject, String fileName, byte[] data) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        File file = new File(fileName);

        try (FileOutputStream outputStream = new FileOutputStream(file)) {
            outputStream.write(data);
        } catch (FileNotFoundException exception) {
            log.error(LogMessage.EXCEPTION, exception.getMessage());
            throw new InternalServerErrorException("Failed to open file!");
        } catch (IOException exception) {
            log.error(LogMessage.EXCEPTION, exception.getMessage());
            throw new InternalServerErrorException("Failed to process file!");
        }

        String content = EmailUtil.constructContent(
                null,
                "Here is your requested attachment.",
                null
        );

        executeMailSender(getFrom.apply(from), to, subject, content, file);
    }

    private void executeMailSender(String from, String to, String subject, String content, File file) {
        MimeMessagePreparator preparator = mimeMessage -> {
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.displayName());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(content, true);

            if (Optional.ofNullable(file).isPresent()) {
                helper.addAttachment(file.getName(), file);
            }
        };

        try {
            mailSender.send(preparator);
        } catch (MailException exception) {
            throw new InternalServerErrorException("Failed to send email: " + exception.getMessage());
        }
    }

    private final Function<String, String> getFrom = customFrom -> Optional.ofNullable(customFrom).isPresent() ? customFrom : oneWayFrom;
}
