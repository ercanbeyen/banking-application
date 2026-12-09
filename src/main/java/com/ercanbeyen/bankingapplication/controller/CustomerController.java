package com.ercanbeyen.bankingapplication.controller;

import com.ercanbeyen.bankingapplication.constant.enums.*;
import com.ercanbeyen.bankingapplication.constant.enums.Currency;
import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.dto.*;
import com.ercanbeyen.bankingapplication.dto.request.AccountActivityFilteringRequest;
import com.ercanbeyen.bankingapplication.dto.response.AccountActivityPreview;
import com.ercanbeyen.bankingapplication.dto.response.CustomerFinancialSummaryResponse;
import com.ercanbeyen.bankingapplication.dto.response.ReceiptPreview;
import com.ercanbeyen.bankingapplication.embeddable.ExpectedTransaction;
import com.ercanbeyen.bankingapplication.embeddable.RegisteredRecipient;
import com.ercanbeyen.bankingapplication.entity.Customer;
import com.ercanbeyen.bankingapplication.exception.InternalServerErrorException;
import com.ercanbeyen.bankingapplication.service.EmailService;
import com.ercanbeyen.bankingapplication.service.UserCredentialsService;
import com.ercanbeyen.bankingapplication.util.*;
import com.ercanbeyen.bankingapplication.util.exporter.PdfExporter;
import com.ercanbeyen.bankingapplication.dto.option.AccountFilteringOption;
import com.ercanbeyen.bankingapplication.dto.option.CustomerFilteringOption;
import com.ercanbeyen.bankingapplication.dto.response.MessageResponse;
import com.ercanbeyen.bankingapplication.service.AccountService;
import com.ercanbeyen.bankingapplication.service.CustomerService;
import com.itextpdf.text.DocumentException;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.validator.constraints.Range;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/customers")
@SecurityRequirement(name = "Bearer Authentication")
public class CustomerController extends UserController<CustomerDto, CustomerFilteringOption> {
    private final CustomerService customerService;
    private final AccountService accountService;
    private final EmailService emailService;

    public CustomerController(CustomerService customerService, AccountService accountService, EmailService emailService, UserCredentialsService userCredentialsService) {
        super(customerService, userCredentialsService);
        this.customerService = customerService;
        this.accountService = accountService;
        this.emailService = emailService;
    }

    @PostAuthorize("hasAuthority('READ_DATA')")
    @GetMapping
    @Override
    public ResponseEntity<List<CustomerDto>> getUsers(CustomerFilteringOption filteringOption) {
        return ResponseEntity.ok(customerService.getUsers(filteringOption));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}")
    @Override
    public ResponseEntity<CustomerDto> getUser(@PathVariable("id") @P("customerId") Integer id) {
        return ResponseEntity.ok(customerService.getUser(id));
    }

    @PreAuthorize("hasAuthority('MANAGE_ENTITY')")
    @PostMapping
    @Override
    public ResponseEntity<CustomerDto> createUser(@RequestBody @Valid CustomerDto request) {
        log.warn(LogMessage.UNUSABLE_METHOD);
        return ResponseEntity.noContent()
                .build();
    }

    @PreAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @PutMapping("/{id}")
    @Override
    public ResponseEntity<CustomerDto> updateUser(@PathVariable("id") @P("customerId") Integer id, @RequestBody @Valid CustomerDto request) {
        EmailUtil.checkEmail(request.getEmail(), UserType.CUSTOMER);
        UserUtil.checkRequest(request);
        return ResponseEntity.ok(customerService.updateUser(id, request));
    }

    @PreAuthorize("hasAuthority('MANAGE_ENTITY')")
    @DeleteMapping("/{id}")
    @Override
    public ResponseEntity<Void> deleteUser(@PathVariable("id") Integer id) {
        customerService.deleteUser(id);
        return ResponseEntity.ok().build();
    }

    @PostAuthorize("hasAuthority('READ_DATA')")
    @GetMapping("/search")
    public ResponseEntity<CustomerDto> getCustomerByNationalId(@RequestParam(value = "nationalId") String nationalId) {
        return ResponseEntity.ok(customerService.getCustomerByNationalId(nationalId));
    }

    @PreAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @PostMapping("/{id}/agreements/{title}")
    public ResponseEntity<MessageResponse<String>> approveAgreement(@PathVariable("id") @P("customerId") Integer id, @PathVariable("title") String title) {
        customerService.approveAgreement(id, title);
        MessageResponse<String> response = new MessageResponse<>(Entity.AGREEMENT.getValue() + " is successfully approved!");
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("#customerId == authentication.principal.id")
    @PatchMapping("/{id}/registered-recipients")
    public ResponseEntity<String> addRegisteredRecipient(@PathVariable("id") @P("customerId") Integer id, @RequestBody @Valid RegisteredRecipient request) {
        return ResponseEntity.ok(customerService.addRegisteredRecipient(id, request));
    }

    @PreAuthorize("#customerId == authentication.principal.id")
    @DeleteMapping("/{id}/registered-recipients/{accountId}")
    public ResponseEntity<String> removeRegisteredRecipient(@PathVariable("id") @P("customerId") Integer id, @PathVariable("accountId") Integer accountId) {
        return ResponseEntity.ok(customerService.removeRegisteredRecipient(id, accountId));
    }

    @PreAuthorize("hasAuthority('READ_DATA') OR #customerNationalId == authentication.principal.username")
    @PostAuthorize("/{nationalId}/financial-summary")
    public ResponseEntity<CustomerFinancialSummaryResponse> calculateFinancialSummary(@PathVariable("nationalId") @P("customerNationalId") String nationalId, @RequestParam("base") Currency baseCurrency) {
        return ResponseEntity.ok(customerService.calculateFinancialSummary(nationalId, baseCurrency));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/accounts")
    public ResponseEntity<List<AccountDto>> getAccounts(@PathVariable("id") @P("customerId") Integer id, AccountFilteringOption option) {
        return ResponseEntity.ok(customerService.getAccounts(id, option));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/accounts/receipt-previews")
    public ResponseEntity<List<ReceiptPreview>> getReceiptPreviews(@PathVariable("id") @P("customerId") Integer id) {
        AccountActivityFilteringRequest request = new AccountActivityFilteringRequest(null, null, null, null, null, Arrays.asList(ChannelType.values()));
        SortedSet<AccountActivityPreview> accountActivityPreviews = new TreeSet<>(Comparator.comparing(AccountActivityPreview::createdAt).reversed());

        customerService.findById(id)
                .getAccounts()
                .forEach(account -> accountActivityPreviews.addAll(accountService.getAccountActivityPreviews(account.getId(), request)));

        List<ReceiptPreview> receiptPreviews = accountActivityPreviews.stream()
                .map(accountActivityPreview -> new ReceiptPreview(accountActivityPreview.accountActivityId(), accountActivityPreview.activityType(), accountActivityPreview.createdAt(), accountActivityPreview.amount()))
                .toList();

        return ResponseEntity.ok(receiptPreviews);
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/notifications")
    public ResponseEntity<List<NotificationDto>> getNotifications(@PathVariable("id") @P("customerId") Integer id) {
        return ResponseEntity.ok(customerService.getNotifications(id));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/money-transfer-orders")
    public ResponseEntity<List<MoneyTransferOrderDto>> getMoneyTransferOrders(
            @PathVariable("id") @P("customerId") Integer id,
            @RequestParam("from") LocalDate fromDate,
            @RequestParam("to") LocalDate toDate,
            @RequestParam(value = "currency", required = false) Currency currency,
            @RequestParam(value = "payment-type", required = false) PaymentType paymentType) {
        MoneyTransferOrderUtil.checkDatesBeforeFiltering(fromDate, toDate);
        return ResponseEntity.ok(customerService.getMoneyTransferOrders(id, fromDate, toDate, currency, paymentType));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/cash-flow-calendar")
    public ResponseEntity<CashFlowCalendarDto> getCashFlowCalendar(
            @PathVariable("id") @P("customerId") Integer id,
            @RequestParam("year") Integer year,
            @RequestParam("month") @Range(min = 1, max = 12, message = "Month should be between {min} and {max}") Integer month) {
        CashFlowCalendarUtil.checkMonthAndYearForCashFlowCalendar(year, month);
        return ResponseEntity.ok(customerService.getCashFlowCalendar(id, year, month));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/expected-transactions")
    public ResponseEntity<List<ExpectedTransaction>> getExpectedTransactions(@PathVariable("id") @P("customerId") Integer id, @RequestParam(value = "month", required = false, defaultValue = "1") Integer month) {
        CashFlowCalendarUtil.checkMonthValueForExpectedTransactions(month);
        return ResponseEntity.ok(customerService.getExpectedTransactions(id, month));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/agreements")
    public ResponseEntity<List<CustomerAgreementDto>> getAgreements(@PathVariable("id") @P("customerId") Integer id) {
        return ResponseEntity.ok(customerService.getAgreements(id));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/registered-recipients")
    public ResponseEntity<List<RegisteredRecipient>> getRegisteredRecipients(@PathVariable("id") @P("customerId") Integer id) {
        return ResponseEntity.ok(customerService.getRegisteredRecipients(id));
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @GetMapping("/{id}/branch-orders")
    public ResponseEntity<List<BranchOrderDto>> getBranchOrders(
            @PathVariable(value = "id") @P(value = "customerId") Integer id,
            @RequestParam(value = "branch-name", required = false) String branchName,
            @RequestParam(value = "from-month", required = false, defaultValue = "1") Integer fromMonth,
            @RequestParam(value = "statuses", required = false) List<BranchOrderStatus> branchOrderStatuses) {
        BranchOrderUtil.checkRequestParametersForGetBranchOrders(fromMonth);
        return ResponseEntity.ok(customerService.getBranchOrders(id, branchName, fromMonth, branchOrderStatuses));
    }

    @PreAuthorize("hasAuthority('READ_DATA')")
    @PostMapping(value = "/{id}/financial-status/report/pdf/download", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadFinancialStatusReportPdf(@PathVariable("id") Integer id) {
        ByteArrayOutputStream byteArrayOutputStream = generateFinancialStatusReportPdf(id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentLength(byteArrayOutputStream.size());
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(AccountActivityUtil.getAttachmentFileName(Integer.toString(id), AttachmentFile.FINANCIAL_STATUS_REPORT, AttachmentFile.Format.PDF))
                .build());

        return ResponseEntity.ok()
                .headers(headers)
                .body(byteArrayOutputStream.toByteArray());
    }

    @PostAuthorize("hasAuthority('READ_DATA') OR #customerId == authentication.principal.id")
    @PostMapping(value = "/{id}/financial-status/report/pdf/email")
    public ResponseEntity<MessageResponse<String>> sendFinancialStatusReportPdf(@PathVariable("id") @P("customerId") Integer id, @RequestParam("to") String email) {
        ByteArrayOutputStream byteArrayOutputStream = generateFinancialStatusReportPdf(id);
        AttachmentFile attachmentFile = AttachmentFile.FINANCIAL_STATUS_REPORT;

        emailService.sendEmail(
                null,
                email,
                attachmentFile.getValue(),
                AccountActivityUtil.getAttachmentFileName(Integer.toString(id), attachmentFile, AttachmentFile.Format.PDF),
                byteArrayOutputStream.toByteArray()
        );

        MessageResponse<String> messageResponse = new MessageResponse<>(ResponseMessage.EMAIL_SENT_SUCCESS);
        return ResponseEntity.ok(messageResponse);
    }

    private ByteArrayOutputStream generateFinancialStatusReportPdf(Integer id) {
        Customer customer = customerService.findById(id);
        Double netBalanceOfCustomer = customerService.calculateNetBalance(id, null, Currency.getDeductionCurrency());
        Map<AccountType, List<List<AccountFinancialStatus>>> accountFinancialStatusesWithConvertedCurrencies = customerService.calculateFinancialStatus(id);
        Map<AccountType, Double> accountTypeNetBalancesWithConvertedCurrencies = new EnumMap<>(AccountType.class);

        for (Map.Entry<AccountType, List<List<AccountFinancialStatus>>> financialStatusOfAccountTypesWithConvertedCurrency : accountFinancialStatusesWithConvertedCurrencies.entrySet()) {
            AccountType accountType = financialStatusOfAccountTypesWithConvertedCurrency.getKey();
            Double balance = customerService.calculateNetBalance(id, accountType, Currency.getDeductionCurrency());
            accountTypeNetBalancesWithConvertedCurrencies.put(accountType, balance);
        }

        try {
            return PdfExporter.generatePdfStreamOfFinancialStatusReport(customer, netBalanceOfCustomer, accountTypeNetBalancesWithConvertedCurrencies, accountFinancialStatusesWithConvertedCurrencies);
        } catch (DocumentException | IOException exception) {
            throw new InternalServerErrorException(exception.getMessage());
        }
    }
}
