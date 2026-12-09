package com.ercanbeyen.bankingapplication.controller;

import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.constant.enums.NewsType;
import com.ercanbeyen.bankingapplication.dto.CustomerDto;
import com.ercanbeyen.bankingapplication.dto.NewsDto;
import com.ercanbeyen.bankingapplication.dto.response.MessageResponse;
import com.ercanbeyen.bankingapplication.security.util.UserDetailsUtil;
import com.ercanbeyen.bankingapplication.service.CustomerService;
import com.ercanbeyen.bankingapplication.service.EmailService;
import com.ercanbeyen.bankingapplication.service.NewsService;
import com.ercanbeyen.bankingapplication.util.EmailUtil;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/news")
@RequiredArgsConstructor
@SecurityRequirement(name = "Bearer Authentication")
public class NewsController {
    private final NewsService newsService;
    private final CustomerService customerService;
    private final EmailService emailService;

    @GetMapping
    public ResponseEntity<List<NewsDto>> getNews(
            @RequestParam(name = "type") NewsType type,
            @RequestParam(name = "page", defaultValue = "0") int pageNumber,
            @RequestParam(name = "size", defaultValue = "10") int pageSize) {
        return ResponseEntity.ok(newsService.getNews(type, pageNumber, pageSize));
    }

    @PreAuthorize("hasRole('PERSONAL_BANKER')")
    @GetMapping("/send")
    public ResponseEntity<MessageResponse<String>> sendNews(
            @RequestParam(name = "ids") List<Integer> ids,
            @RequestParam(name = "to") String customerNationalId) {
        List<NewsDto> newsDtos = newsService.getNews(ids);

        CustomerDto recipientCustomer = customerService.getCustomerByNationalId(customerNationalId);
        UserDetails userDetails = UserDetailsUtil.getUserDetailsOfLoggedInUser();
        CustomerDto senderCustomer = customerService.getCustomerByNationalId(userDetails.getUsername());

        String subject = Entity.NEWS.getValue();
        String body = """
                Here is the news &#128071;<br><br>
                Link: <a href=%s>%s</a>
                """;

        String footer = """
                <br><br>
                <footer>
                    Best regards,<br>
                    %s
                </footer>
                """;

        newsDtos.forEach(newsDto -> emailService.sendEmail(
                senderCustomer.getEmail(),
                recipientCustomer.getEmail(),
                subject,
                String.format(
                        EmailUtil.constructContent(
                                recipientCustomer.getFullName(),
                                body,
                                footer
                        ),
                        newsDto.getUrl(),
                        newsDto.getTitle(),
                        senderCustomer.getFullName()
                )
        ));

        MessageResponse<String> response = new MessageResponse<>(subject + " are successfully sent!");
        return ResponseEntity.ok(response);
    }
}
