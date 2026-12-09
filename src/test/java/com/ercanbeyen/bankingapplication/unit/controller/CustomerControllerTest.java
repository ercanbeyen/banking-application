package com.ercanbeyen.bankingapplication.unit.controller;

import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.controller.CustomerController;
import com.ercanbeyen.bankingapplication.dto.CustomerDto;
import com.ercanbeyen.bankingapplication.factory.MockCustomerFactory;
import com.ercanbeyen.bankingapplication.dto.option.CustomerFilteringOption;
import com.ercanbeyen.bankingapplication.service.impl.CustomerServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.time.Month;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Slf4j
@ExtendWith(MockitoExtension.class)
@DisplayName("Customer Controller Unit Test")
class CustomerControllerTest {
    private static final String TESTED_CLASS = "Customer Controller";

    @InjectMocks
    private CustomerController customerController;
    @Mock
    private CustomerServiceImpl customerService;

    private List<CustomerDto> customerDtos;

    @BeforeAll
    static void start() {
      log.info(LogMessage.Test.START, LogMessage.Test.UNIT, TESTED_CLASS);
    }

    @AfterAll
    static void end() {
        log.info(LogMessage.Test.END, LogMessage.Test.UNIT, TESTED_CLASS);
    }

    @BeforeEach
    void setUp() {
        log.info(LogMessage.Test.SETUP);
        customerDtos = MockCustomerFactory.generateMockCustomerDtos();
    }

    @AfterEach
    void tearDown() {
        log.info(LogMessage.Test.TEAR_DOWN);
    }

    @Test
    @DisplayName("Happy path test: Get customers case")
    void givenFilteringOption_whenGetUsers_thenReturnCustomerDtos() {
        // given
        CustomerFilteringOption filteringOption = new CustomerFilteringOption();
        filteringOption.setBirthDate(LocalDate.of(1980, Month.NOVEMBER, 15));

        doReturn(customerDtos)
                .when(customerService)
                .getUsers(any());

        // when
        ResponseEntity<List<CustomerDto>> responseEntity = customerController.getUsers(filteringOption);

        verify(customerService, times(1)).getUsers(any());

        assumeFalse(responseEntity.getBody() == null);
        assertEquals(customerDtos.size(), responseEntity.getBody().size());

    }

    @Test
    @DisplayName("Happy path test: Get customer case")
    void givenId_whenGetUser_thenReturnCustomerDto() {
        // given
        doReturn(customerDtos.getFirst())
                .when(customerService)
                .getUser(any());

        // when
        ResponseEntity<CustomerDto> responseEntity = customerController.getUser(1);

        // then
        verify(customerService, times(1)).getUser(any());

        assertEquals(HttpStatus.OK, responseEntity.getStatusCode());
    }

    @Test
    @DisplayName("Happy path test: Update customer case")
    void givenIdAndCustomerDto_whenUpdateUser_thenReturnCustomerDto() {
        // given
        String email = "test_updated@email.com";
        CustomerDto request = getUpdateMockCustomerDtoRequest(email);

        doReturn(request)
                .when(customerService)
                .updateUser(anyInt(), any());

        // when
        ResponseEntity<CustomerDto> responseEntity = customerController.updateUser(1, request);

        // then
        verify(customerService, times(1)).updateUser(anyInt(), any());

        assumeFalse(responseEntity.getBody() == null);
        assertEquals(email, responseEntity.getBody().getEmail());
    }

    private CustomerDto getUpdateMockCustomerDtoRequest(String email) {
        CustomerDto request = customerDtos.getFirst();
        request.setEmail(email);
        return request;
    }
}
