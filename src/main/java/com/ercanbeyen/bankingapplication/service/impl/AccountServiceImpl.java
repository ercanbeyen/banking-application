package com.ercanbeyen.bankingapplication.service.impl;

import com.ercanbeyen.bankingapplication.constant.enums.*;
import com.ercanbeyen.bankingapplication.constant.enums.Currency;
import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.constant.query.SummaryField;
import com.ercanbeyen.bankingapplication.dto.*;
import com.ercanbeyen.bankingapplication.dto.request.AccountActivityFilteringRequest;
import com.ercanbeyen.bankingapplication.dto.request.MoneyExchangeRequest;
import com.ercanbeyen.bankingapplication.dto.request.MoneyTransferRequest;
import com.ercanbeyen.bankingapplication.dto.response.AccountActivityPreview;
import com.ercanbeyen.bankingapplication.embeddable.Address;
import com.ercanbeyen.bankingapplication.entity.Account;
import com.ercanbeyen.bankingapplication.entity.Branch;
import com.ercanbeyen.bankingapplication.entity.Customer;
import com.ercanbeyen.bankingapplication.exception.*;
import com.ercanbeyen.bankingapplication.helper.DepositAccountHelper;
import com.ercanbeyen.bankingapplication.helper.DailyActivityLimitHelper;
import com.ercanbeyen.bankingapplication.mapper.AccountMapper;
import com.ercanbeyen.bankingapplication.dto.option.AccountActivityFilteringOption;
import com.ercanbeyen.bankingapplication.dto.option.AccountFilteringOption;
import com.ercanbeyen.bankingapplication.repository.AccountRepository;
import com.ercanbeyen.bankingapplication.dto.response.CustomerStatisticsResponse;
import com.ercanbeyen.bankingapplication.security.util.UserDetailsUtil;
import com.ercanbeyen.bankingapplication.service.*;
import com.ercanbeyen.bankingapplication.util.AccountUtil;
import com.ercanbeyen.bankingapplication.util.LoggingUtil;
import com.ercanbeyen.bankingapplication.util.TermDepositInterestRateUtil;
import com.ercanbeyen.bankingapplication.view.entity.ExchangeView;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountServiceImpl implements AccountService {
    private static final Currency DEDUCTION_CURRENCY = Currency.getDeductionCurrency();

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final CustomerService customerService;
    private final TransactionService transactionService;
    private final NotificationService notificationService;
    private final AccountActivityService accountActivityService;
    private final BranchService branchService;
    private final AtmService atmService;
    private final DailyActivityLimitHelper dailyActivityLimitHelper;
    private final AgreementService agreementService;
    private final ExchangeService exchangeService;
    private final TimeZoneService timeZoneService;
    private final DeductionService deductionService;
    private final DepositAccountHelper depositAccountHelper;

    @Override
    public List<AccountDto> getEntities(AccountFilteringOption filteringOption) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Predicate<Account> accountPredicate = account -> {
            boolean typeFilter = (Optional.ofNullable(filteringOption.getType()).isEmpty() || filteringOption.getType() == account.getType());
            boolean depositMaturityDateFilter = (Optional.ofNullable(filteringOption.getDepositMaturityDate())).isEmpty() || filteringOption.getDepositMaturityDate().equals(account.getDepositMaturityDate());
            boolean timeFilter = (Optional.ofNullable(filteringOption.getCreatedAt()).isEmpty() || filteringOption.getCreatedAt().isEqual(LocalDate.ofInstant(account.getCreatedAt(), ZoneId.systemDefault())));
            boolean blockedFilter = (Optional.ofNullable(filteringOption.getIsBlocked()).isEmpty() || filteringOption.getIsBlocked() == account.isBlocked());
            boolean closedAtFilter = (Optional.ofNullable(filteringOption.getIsClosed()).isEmpty() || filteringOption.getIsClosed() == (Optional.ofNullable(account.getClosedAt()).isPresent()));
            return typeFilter && depositMaturityDateFilter && timeFilter && blockedFilter && closedAtFilter;
        };

        return accountRepository.findAll()
                .stream()
                .filter(accountPredicate)
                .sorted(Comparator.comparing(Account::getCreatedAt).reversed())
                .map(accountMapper::entityToDto)
                .toList();
    }

    @Override
    public AccountDto getEntity(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return accountMapper.entityToDto(findById(id));
    }

    @Transactional
    @Override
    public AccountDto createEntity(AccountDto request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = accountMapper.dtoToEntity(request);
        Customer customer = customerService.findByNationalId(request.getCustomerNationalId());
        Branch branch = branchService.findByName(request.getBranchName());
        AccountType accountType = account.getType();

        String entity = Entity.ACCOUNT.getValue();

        if (accountType == AccountType.DEPOSIT) {
            log.info("Account type is {}. So, agreements and interest rate will be assigned", accountType.getValue());
            agreementService.approveAgreements(AgreementSubject.DEPOSIT_ACCOUNT, customer);

            log.info("{} is {}, so update interest rate and balance after next {}", entity, accountType.getValue(), Entity.TERM_DEPOSIT_INTEREST_RATE.getValue());
            depositAccountHelper.updateDepositAccountFields(account, request.getDepositMaturity(), 0);
        }

        account.setCustomer(customer);
        account.setBranch(branch);

        Account savedAccount = accountRepository.save(account);
        log.info(LogMessage.RESOURCE_CREATE_SUCCESS, entity, savedAccount.getId());

        TransactionInformation transactionInformation = getTransactionPlaceForStatusUpdate(account.getBranch().getAddress());
        transactionService.createAccountActivityForAccountStatusUpdate(account, ActivityType.ACCOUNT_OPENING, transactionInformation);

        return accountMapper.entityToDto(savedAccount);
    }

    @Transactional
    @Override
    public AccountDto updateEntity(Integer id, AccountDto request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findActiveAccountById(id);
        Branch branch = branchService.findByName(request.getBranchName());

        Address addressOfOldBranch = account.getBranch().getAddress();
        Address addressOfNewBranch = branch.getAddress();

        ZoneId zoneIdOfOldBranch = timeZoneService.getZoneId(addressOfOldBranch.getCountry(), addressOfOldBranch.getCity())
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, "Time Zone of old branch")));

        ZoneId zoneIdOfNewBranch = timeZoneService.getZoneId(addressOfNewBranch.getCountry(), addressOfNewBranch.getCity())
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, "Time Zone of new branch")));

        if (!zoneIdOfOldBranch.equals(zoneIdOfNewBranch)) {
            throw new ResourceConflictException("Time Zone of account cannot be updated!");
        }

        account.setBranch(branch);

        if (account.getType() == AccountType.DEPOSIT && !Objects.equals(account.getDepositMaturity(), request.getDepositMaturity())) {
            log.info(LogMessage.DEPOSIT_ACCOUNT_FIELDS_SHOULD_UPDATE);
            double transactionFee = deductionService.getDeduction(ActivityType.INTEREST_INCOME).amount();
            depositAccountHelper.updateDepositAccountFields(account, request.getDepositMaturity(), transactionFee);
        }

        return accountMapper.entityToDto(accountRepository.save(account));
    }

    @Override
    public void deleteEntity(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        log.warn(LogMessage.UNUSABLE_METHOD);
    }

    @Override
    public void depositMoney(Integer id, ActivityType activityType, Double amount, ChannelInformation channelInformation, BranchOrderInformation branchOrderInformation) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findActiveAccountById(id);
        AccountUtil.checkAccountActivityAndAccountTypeMatch(account.getType(), AccountType.CURRENT, activityType);

        checkActivityAmountsOfCustomer(account, amount, activityType, channelInformation.channelType());

        TransactionInformation transactionInformation = getTransactionPlaceMoneyDepositAndWithdrawal(channelInformation);

        String entity = Entity.ACCOUNT.getValue().toLowerCase();
        String cashFlowExplanation = entity + " " + account.getId() + " deposited " + amount + " " + account.getCurrency();
        transactionService.applyAccountActivityForSingleAccount(activityType, amount, account, cashFlowExplanation, transactionInformation, branchOrderInformation);

        String message = String.format("%s %s has been deposited into your %s %s", amount, account.getCurrency(), entity, account.getId());
        NotificationDto notificationDto = new NotificationDto(account.getCustomer().getNationalId(), String.format(message, amount, account.getCurrency(), entity, account.getId()));

        notificationService.sendNotification(notificationDto);
    }

    @Override
    public void withdrawMoney(Integer id, ActivityType activityType, Double amount, ChannelInformation channelInformation, BranchOrderInformation branchOrderInformation) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findActiveAccountById(id);
        AccountUtil.checkAccountActivityAndAccountTypeMatch(account.getType(), AccountType.CURRENT, activityType);

        checkActivityAmountsOfCustomer(account, amount, activityType, channelInformation.channelType());

        TransactionInformation transactionInformation = getTransactionPlaceMoneyDepositAndWithdrawal(channelInformation);

        String entity = Entity.ACCOUNT.getValue();
        String cashFlowExplanation = entity + " " + account.getId() + " withdrew " + amount + " " + account.getCurrency();
        transactionService.applyAccountActivityForSingleAccount(activityType, amount, account, cashFlowExplanation, transactionInformation, branchOrderInformation);

        String message = String.format("%s %s has been withdrawn from your %s %s", amount, account.getCurrency(), entity.toLowerCase(), account.getId());
        NotificationDto notificationDto = new NotificationDto(account.getCustomer().getNationalId(), String.format(message, amount, account.getCurrency(), entity, account.getId()));
        notificationService.sendNotification(notificationDto);
    }

    @Override
    public String payInterestIncome(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findActiveAccountById(id);

        if (!checkAccountForPeriodicMoneyAdd(account)) {
            return "Maturity date has not arrived yet";
        }

        Double amount = DepositAccountHelper.calculateInterestIncome(account.getBalance(), account.getDepositMaturity(), account.getInterestRate());
        ActivityType activityType = ActivityType.INTEREST_INCOME;

        Address address = account.getBranch().getAddress();
        ZoneId zoneId = timeZoneService.getZoneId(address.getCountry(), address.getCity())
                .orElse(ZoneId.systemDefault());

        TransactionInformation transactionInformation = new TransactionInformation(
                ChannelType.placeNameForSystemChannel(),
                ChannelType.SYSTEM,
                zoneId
        );

        String entity = Entity.ACCOUNT.getValue().toLowerCase();
        String cashFlowExplanation = amount + " " + account.getCurrency() + " is transferred to " + entity + " " + account.getId();

        try {
            transactionService.applyAccountActivityForSingleAccount(activityType, amount, account, cashFlowExplanation, transactionInformation, null);
        } catch (ResourceExpectationFailedException exception) {
            account.setDepositMaturityDate(LocalDate.now(ZoneId.systemDefault()).plusMonths(account.getDepositMaturity()));
            accountRepository.save(account);
            return exception.getMessage();
        } catch (Exception exception) {
            throw new InternalServerErrorException(exception.getMessage());
        }

        NotificationDto notificationDto = new NotificationDto(account.getCustomer().getNationalId(), String.format("Term of your %s is deposit %s has been renewed.", account.getCurrency(), entity));
        notificationService.sendNotification(notificationDto);

        return String.format(ResponseMessage.SUCCESS, activityType.getValue() + " transfer");
    }

    @Override
    public void transferMoney(MoneyTransferRequest request, ChannelInformation channelInformation, BranchOrderInformation branchOrderInformation) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account senderAccount = findActiveAccountById(request.senderAccountId());
        Account recipientAccount = findActiveAccountById(request.recipientAccountId());

        ActivityType activityType = ActivityType.MONEY_TRANSFER;
        Double amount = request.amount();
        Currency currency = senderAccount.getCurrency();

        checkAccountsBeforeMoneyTransfer(senderAccount, recipientAccount);

        Account deducteeAccount = getDeducteeAccount(activityType, request.deducteeAccountId(), List.of(senderAccount, recipientAccount));
        boolean areAccountsOwnedBySameCustomer = Objects.equals(senderAccount.getCustomer().getId(), recipientAccount.getCustomer().getId());

        if (!areAccountsOwnedBySameCustomer) {
            checkActivityAmountsOfCustomer(senderAccount, amount, activityType, channelInformation.channelType());
        }

        TransactionInformation transactionInformation = getTransactionPlaceForMoneyTransfer(channelInformation, senderAccount.getBranch().getAddress());
        transactionService.transferMoneyBetweenAccounts(request, amount, senderAccount, recipientAccount, deducteeAccount, transactionInformation, branchOrderInformation);

        if (!areAccountsOwnedBySameCustomer) {
            String entity = Entity.ACCOUNT.getValue().toLowerCase();

            NotificationDto senderNotificationDto = new NotificationDto(senderAccount.getCustomer().getNationalId(), String.format("%s %s money transfer has been made from your %s.", amount, currency, entity));
            NotificationDto recipientNotificationDto = new NotificationDto(recipientAccount.getCustomer().getNationalId(), String.format("%s %s money transfer has been made to your %s.", amount, currency, entity));

            notificationService.sendNotification(senderNotificationDto);
            notificationService.sendNotification(recipientNotificationDto);
        }
    }

    @Override
    public void exchangeMoney(MoneyExchangeRequest request, ChannelInformation channelInformation, BranchOrderInformation branchOrderInformation) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account sellerAccount = findActiveAccountById(request.sellerAccountId());
        Account buyerAccount = findActiveAccountById(request.buyerAccountId());

        checkAccountsBeforeMoneyExchange(sellerAccount, buyerAccount);

        ActivityType activityType = ActivityType.MONEY_EXCHANGE;
        checkActivityAmountsOfCustomer(sellerAccount, request.amount(), activityType, channelInformation.channelType());

        Account deducteeAccount = getDeducteeAccount(activityType, request.deducteeAccountId(), List.of(sellerAccount, buyerAccount));
        TransactionInformation transactionInformation = getTransactionPlaceForMoneyExchange(channelInformation, sellerAccount, buyerAccount);
        transactionService.exchangeMoneyBetweenAccounts(request, sellerAccount, buyerAccount, deducteeAccount, transactionInformation, branchOrderInformation);
    }

    @Transactional
    @Override
    public void updateBlockStatus(Integer id, boolean status) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findById(id);
        checkAccountClosed(account);

        String entity = Entity.ACCOUNT.getValue();

        if (account.isBlocked() == status) {
            log.warn("Same blocking status was applied to the {} {}", entity, id);
            return;
        }

        ActivityType activityType = status ? ActivityType.ACCOUNT_BLOCK_ADD : ActivityType.ACCOUNT_BLOCK_REMOVAL;

        account.setBlocked(status);
        accountRepository.save(account);

        TransactionInformation transactionInformation = getTransactionPlaceForStatusUpdate(account.getBranch().getAddress());
        transactionService.createAccountActivityForAccountStatusUpdate(account, activityType, transactionInformation);
    }

    @Transactional
    @Override
    public void closeAccount(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findActiveAccountById(id);
        double balance = account.getBalance();

        if (balance != 0) {
            String entity = Entity.ACCOUNT.getValue().toLowerCase();
            throw new ResourceConflictException(String.format("In order to close %s, balance of the %s must be zero. Currently balance is %s. Please Withdraw or transfer the remaining money.", entity, balance, entity));
        }

        account.setClosedAt(Instant.now());
        accountRepository.save(account);

        TransactionInformation transactionInformation = getTransactionPlaceForStatusUpdate(account.getBranch().getAddress());
        transactionService.createAccountActivityForAccountStatusUpdate(account, ActivityType.ACCOUNT_CLOSING, transactionInformation);
    }

    @Override
    public Integer getTotalActiveAccounts(AccountType type, Currency currency, String city) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return accountRepository.getTotalAccountsByCityAndTypeAndCurrency(city, type.name(), currency.name());
    }

    @Override
    public List<CustomerStatisticsResponse> getCustomersHaveMaximumBalance(AccountType type, Currency currency) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return accountRepository.getCustomersHaveMaximumBalanceByTypeAndCurrency(type, currency);
    }

    @Override
    public List<AccountActivityPreview> getAccountActivityPreviews(Integer id, AccountActivityFilteringRequest request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findById(id);

        UserDetails userDetails = UserDetailsUtil.getUserDetailsOfLoggedInUser();

        if (Optional.ofNullable(account.getClosedAt()).isPresent() && !UserDetailsUtil.getEPermissions(userDetails).contains(EPermission.READ_DATA)) {
            throw new AccessDeniedException(String.format(ResponseMessage.ACCESS_DENIED, ResponseMessage.USER_CANNOT_ACCESS_TO_ACCOUNT));
        }

        log.info("User can access to the account!");

        List<AccountActivityDto> accountActivityDtos = getAccountActivitiesOfAccount(account, request);
        List<AccountActivityPreview> accountActivityPreviews = new ArrayList<>();

        accountActivityDtos.forEach(accountActivityDto -> {
            Address address = account.getBranch().getAddress();
            ZoneId zoneId = timeZoneService.getZoneId(address.getCountry(), address.getCity())
                    .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, "Time Zone of branch")));

            BalanceActivity balanceActivity = switch (accountActivityDto.type()) {
                case MONEY_DEPOSIT, INTEREST_INCOME -> BalanceActivity.INCREASE;
                case WITHDRAWAL, DEDUCTION -> BalanceActivity.DECREASE;
                case MONEY_TRANSFER, MONEY_EXCHANGE -> accountActivityDto.senderAccountId().equals(id) ? BalanceActivity.DECREASE : BalanceActivity.INCREASE;
                default -> BalanceActivity.STABLE;
            };

            AccountActivityPreview accountActivityPreview = new AccountActivityPreview(
                    accountActivityDto.id(),
                    accountActivityDto.type(),
                    balanceActivity,
                    accountActivityDto.amount(),
                    accountActivityDto.channelType(),
                    LocalDateTime.ofInstant(accountActivityDto.createdAt(), zoneId)
            );

            accountActivityPreviews.add(accountActivityPreview);
        });

        return accountActivityPreviews;
    }

    @Override
    public Account getDeducteeAccount(ActivityType activityType, Integer extraDeducteeAccountId, List<Account> accounts) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        return switch (activityType) {
            case ActivityType.MONEY_TRANSFER -> {
                Account senderAccount = accounts.getFirst();

                if (senderAccount.getCurrency() == DEDUCTION_CURRENCY) {
                    yield senderAccount;
                }

                yield findDeducteeAccountById(extraDeducteeAccountId, senderAccount.getCustomer().getId());
            }
            case ActivityType.MONEY_EXCHANGE -> {
                Account sellerAccount = accounts.getFirst();
                Account buyerAccount = accounts.getLast();

                if (sellerAccount.getCurrency() == DEDUCTION_CURRENCY) {
                    yield sellerAccount;
                } else if (buyerAccount.getCurrency() == DEDUCTION_CURRENCY) {
                    yield buyerAccount;
                }

                yield findDeducteeAccountById(extraDeducteeAccountId, sellerAccount.getCustomer().getId());
            }
            default -> throw new InternalServerErrorException("Unknown activity type for getting deductee account");
        };
    }

    private Account findDeducteeAccountById(Integer accountId, Integer customerId) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        if (Optional.ofNullable(accountId).isEmpty()) {
            throw new ResourceConflictException("Extra deductee account required!");
        }

        Account account = findActiveAccountById(accountId);

        if (!Objects.equals(account.getCustomer().getId(), customerId)) {
            throw new ResourceConflictException("Customer of account is different!");
        }

        if (account.getCurrency() != DEDUCTION_CURRENCY || account.getType() != AccountType.CURRENT) {
            throw new ResourceConflictException("Invalid account for deduction!");
        }

        return account;
    }

    @Override
    public Account findActiveAccountById(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Account account = findById(id);
        checkAccountBlocked(account);
        checkAccountClosed(account);

        log.info(LogMessage.RESOURCE_FOUND, "Active " + Entity.ACCOUNT.getValue().toLowerCase());

        return account;
    }

    @Override
    public Account findById(Integer id) {
        String entity = Entity.ACCOUNT.getValue();
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, entity)));

        log.info(LogMessage.RESOURCE_FOUND, entity);

        return account;
    }

    @Override
    public void checkAccountsBeforeMoneyTransfer(Account senderAccount, Account recipientAccount) {
        if (senderAccount.getCurrency() != recipientAccount.getCurrency()) {
            throw new ResourceConflictException(String.format(ResponseMessage.UNPAIRED_CURRENCIES, "same"));
        }

        if (senderAccount.getCustomer().getNationalId().equals(recipientAccount.getCustomer().getNationalId())) {
            String accountEntity = Entity.ACCOUNT.getValue().toLowerCase();
            String customerEntity = Entity.CUSTOMER.getValue().toLowerCase();

            log.warn("Same {} is transferring money between {}s", customerEntity, accountEntity);
            AccountType expectedAccountType = AccountType.CURRENT;

            if (senderAccount.getType() != expectedAccountType && recipientAccount.getType() != expectedAccountType) {
                log.error("There should be at least 1 {} {} in money transfer between {}s of the same {}", accountEntity, expectedAccountType.getValue().toLowerCase(), accountEntity, customerEntity);
                throw new ResourceConflictException(AccountType.DEPOSIT.getValue() + " " + accountEntity + "s cannot transfer money between themselves");
            }

            return;
        }

        AccountUtil.checkTypesOfAccountsBeforeMoneyTransferAndExchange(senderAccount.getType(), recipientAccount.getType(), ActivityType.MONEY_TRANSFER);
    }

    private List<AccountActivityDto> getAccountActivitiesOfAccount(Account account, AccountActivityFilteringRequest request) {
        Comparator<AccountActivityDto> accountActivityComparator = Comparator.comparing(AccountActivityDto::createdAt).reversed();
        BalanceActivity balanceActivity = request.balanceActivity();
        int id = account.getId();
        Set<AccountActivityDto> accountActivityDtos = new HashSet<>();

        if (Optional.ofNullable(balanceActivity).isPresent()) {
            accountActivityDtos = getFilteredAccountActivities(id, request, balanceActivity, account);
        } else {
            for (BalanceActivity currentBalanceActivity : BalanceActivity.values()) {
                accountActivityDtos.addAll(getFilteredAccountActivities(id, request, currentBalanceActivity, account));
            }
        }

        return accountActivityDtos.stream()
                .sorted(accountActivityComparator)
                .toList();
    }

    private Set<AccountActivityDto> getFilteredAccountActivities(Integer id, AccountActivityFilteringRequest request, BalanceActivity balanceActivity, Account account) {
        return switch (balanceActivity) {
            case DECREASE -> {
                AccountActivityFilteringOption filteringOption = new AccountActivityFilteringOption(
                        request.activityTypes(), id, null, request.minimumAmount(), request.fromDate(), request.toDate(), request.channelTypes());
                yield accountActivityService.getAccountActivitiesOfParticularAccounts(filteringOption, account.getCurrency());
            }
            case INCREASE -> {
                AccountActivityFilteringOption filteringOption = new AccountActivityFilteringOption(
                        request.activityTypes(), null, id, request.minimumAmount(), request.fromDate(), request.toDate(), request.channelTypes());
                yield accountActivityService.getAccountActivitiesOfParticularAccounts(filteringOption, account.getCurrency());
            }
            case STABLE -> {
                AccountActivityFilteringOption filteringOption = new AccountActivityFilteringOption(
                        request.activityTypes(), null, null, null, request.fromDate(), request.toDate(), request.channelTypes());
                yield accountActivityService.getAccountActivities(filteringOption)
                        .stream()
                        .filter(accountActivityDto -> {
                            Map<String, Object> summary = accountActivityDto.summary();
                            String accountActivity = (String) summary.get(SummaryField.ACCOUNT_ACTIVITY);

                            boolean accountIdExists = summary.containsKey(SummaryField.ACCOUNT_IDENTITY)
                                    && summary.get(SummaryField.ACCOUNT_IDENTITY) == id;

                            boolean accountActivityMatches = ActivityType.getAccountStatusUpdatingActivities()
                                    .stream()
                                    .map(ActivityType::getValue)
                                    .anyMatch(activityType -> activityType.equals(accountActivity));

                            return accountIdExists && accountActivityMatches;
                        })
                        .collect(Collectors.toSet());
            }
        };
    }

    private static void checkAccountsBeforeMoneyExchange(Account sellerAccount, Account buyerAccount) {
        if (sellerAccount.getCurrency() == buyerAccount.getCurrency()) {
            throw new BadRequestException(String.format(ResponseMessage.UNPAIRED_CURRENCIES, "different"));
        }

        ActivityType activityType = ActivityType.MONEY_EXCHANGE;

        if (!buyerAccount.getCustomer().getNationalId().equals(sellerAccount.getCustomer().getNationalId())) {
            throw new ResourceConflictException(String.format("%s between different customers is disallowed", activityType.getValue()));
        }

        AccountUtil.checkTypesOfAccountsBeforeMoneyTransferAndExchange(sellerAccount.getType(), buyerAccount.getType(), activityType);
    }

    private void checkActivityAmountsOfCustomer(Account account, Double amount, ActivityType activityType, ChannelType channelType) {
        if (channelType == ChannelType.channelExemptFromDailyActivityLimit()) {
            log.info("There is no daily activity limit for transactions made at the {}", channelType.getValue());
            return;
        }

        List<ChannelType> channelTypes = new ArrayList<>(activityType.getAvailableChannelTypes());
        channelTypes.remove(ChannelType.channelExemptFromDailyActivityLimit());

        List<Account> accountsUnderReview = account.getCustomer()
                .getAccounts()
                .stream()
                .filter(accountOfCustomer -> accountOfCustomer.getType() == AccountType.CURRENT)
                .toList();

        Set<AccountActivityDto> accountActivityDtos = new HashSet<>();

        for (Account accountUnderReview : accountsUnderReview) {
            AccountActivityFilteringOption filteringOption = constructAccountActivityFilteringOptionForDailyAccountActivityCheck(accountUnderReview.getId(), activityType, channelTypes);
            accountActivityDtos.addAll(accountActivityService.getAccountActivitiesOfParticularAccounts(filteringOption, account.getCurrency()));
        }

        double dailyActivityAmountOfCustomer = accountActivityDtos.stream()
                .map(AccountActivityDto::amount)
                .reduce(0D, Double::sum);

        log.info("Daily activity amount of customer: {}", dailyActivityAmountOfCustomer);
        dailyActivityAmountOfCustomer += amount;
        log.info("Updated daily activity amount of customer: {}", dailyActivityAmountOfCustomer);

        dailyActivityLimitHelper.checkActivityLimits(activityType, amount);
    }

    private TransactionInformation getTransactionPlaceForStatusUpdate(Address address) {
        ZoneId zoneId = getZoneId(address);

        return new TransactionInformation(
                ChannelType.placeNameForSystemChannel(),
                ChannelType.SYSTEM,
                zoneId
        );
    }

    private TransactionInformation getTransactionPlaceMoneyDepositAndWithdrawal(ChannelInformation channelInformation) {
        ChannelType channelType = channelInformation.channelType();
        Integer channelId = channelInformation.channelId();

        ChannelDto requestedChannel = switch (channelType) {
            case BRANCH -> branchService.getEntity(channelId);
            case ATM -> atmService.getEntity(channelId);
            default -> throw new BadRequestException(ResponseMessage.UNACCEPTABLE_CHANNEL);
        };

        ZoneId zoneId = getZoneId(requestedChannel.getAddress());

        return new TransactionInformation(
                requestedChannel.getName(),
                channelType,
                zoneId
        );
    }

    private TransactionInformation getTransactionPlaceForMoneyTransfer(ChannelInformation channelInformation, Address senderAccountAddress) {
        ChannelType channelType = channelInformation.channelType();
        Integer channelId = channelInformation.channelId();

        ChannelDto channelDto = switch (channelType) {
            case ATM -> atmService.getEntity(channelId);
            case BRANCH -> branchService.getEntity(channelId);
            case MOBILE_BANKING, INTERNET_BANKING -> {
                ChannelDto requestedChannel = new ChannelDto();
                requestedChannel.setName(ChannelType.placeNameForSystemChannel());
                requestedChannel.setAddress(senderAccountAddress);
                yield requestedChannel;
            }
            default -> throw new BadRequestException(ResponseMessage.UNACCEPTABLE_CHANNEL);
        };

        Address address = channelDto.getAddress();
        ZoneId zoneId = getZoneId(address);

        return new TransactionInformation(
                channelDto.getName(),
                channelType,
                zoneId
        );
    }

    private TransactionInformation getTransactionPlaceForMoneyExchange(ChannelInformation channelInformation, Account sellerAccount, Account buyerAccount) {
        ChannelType channelType = channelInformation.channelType();
        Integer channelId = channelInformation.channelId();

        ChannelDto channelDto = switch (channelType) {
            case ATM -> atmService.getEntity(channelId);
            case BRANCH -> branchService.getEntity(channelId);
            case MOBILE_BANKING, INTERNET_BANKING -> {
                ChannelDto requestedChannel = new ChannelDto();
                requestedChannel.setName(ChannelType.placeNameForSystemChannel());

                Currency sellerAccountCurrency = sellerAccount.getCurrency();
                Currency buyerAccountCurrency = sellerAccount.getCurrency();

                ExchangeView exchangeView = exchangeService.getExchangeView(sellerAccountCurrency, buyerAccountCurrency);
                Address addressOfTargetCurrency = exchangeView.getTargetCurrency() == sellerAccountCurrency
                        ? sellerAccount.getBranch().getAddress()
                        : buyerAccount.getBranch().getAddress();

                requestedChannel.setAddress(addressOfTargetCurrency);

                yield requestedChannel;
            }
            default -> throw new BadRequestException(ResponseMessage.UNACCEPTABLE_CHANNEL);
        };

        ZoneId zoneId = getZoneId(channelDto.getAddress());

        return new TransactionInformation(
                channelDto.getName(),
                channelType,
                zoneId
        );
    }

    private static boolean checkAccountForPeriodicMoneyAdd(Account account) {
        AccountUtil.checkAccountActivityAndAccountTypeMatch(account.getType(), AccountType.DEPOSIT, ActivityType.INTEREST_INCOME);
        TermDepositInterestRateUtil.checkValidityOfDepositMaturity(account.getDepositMaturity());
        return account.getDepositMaturityDate().isEqual(LocalDate.now(ZoneId.systemDefault()));
    }

    private static AccountActivityFilteringOption constructAccountActivityFilteringOptionForDailyAccountActivityCheck(Integer accountId, ActivityType activityType, List<ChannelType> channelTypes) {
        Integer[] accountIds = new Integer[2]; // first integer is sender id, second integer is recipient id

        switch (activityType) {
            case ActivityType.WITHDRAWAL, ActivityType.MONEY_TRANSFER,
                 ActivityType.MONEY_EXCHANGE -> accountIds[0] = accountId;
            case ActivityType.MONEY_DEPOSIT -> accountIds[1] = accountId;
            default -> throw new ResourceConflictException(ResponseMessage.IMPROPER_ACCOUNT_ACTIVITY);
        }

        LocalDate today = LocalDate.ofInstant(Instant.now(), ZoneId.systemDefault());

        return new AccountActivityFilteringOption(
                List.of(activityType),
                accountIds[0],
                accountIds[1],
                null,
                today,
                today,
                channelTypes
        );
    }

    private static void checkAccountBlocked(Account account) {
        String entity = Entity.ACCOUNT.getValue();
        int id = account.getId();

        if (account.isBlocked()) {
            log.error("{} {} has been blocked", entity, id);
            throw new ResourceConflictException(ResponseMessage.IMPROPER_ACCOUNT + ". It has been blocked");
        }

        log.info("{} {} has not been blocked", entity, id);
    }

    private static void checkAccountClosed(Account account) {
        String entity = Entity.ACCOUNT.getValue();
        int id = account.getId();
        Instant closedAt = account.getClosedAt();

        if (Optional.ofNullable(closedAt).isPresent()) {
            log.error("{} {} has already been closed at {}", entity, id, closedAt);
            throw new ResourceConflictException(String.format("%s. It has already been closed at %s", ResponseMessage.IMPROPER_ACCOUNT, closedAt));
        }

        log.info("{} {} has not been closed", entity, id);
    }

    private ZoneId getZoneId(Address address) {
        return timeZoneService.getZoneId(address.getCountry(), address.getCity()).orElseGet(ZoneId::systemDefault);
    }
}
