package com.ercanbeyen.bankingapplication.service;


public interface EmailService {
    void sendEmail(String from, String to, String subject, String content);
    void sendEmail(String from, String to, String subject, String fileName, byte[] data);
}
