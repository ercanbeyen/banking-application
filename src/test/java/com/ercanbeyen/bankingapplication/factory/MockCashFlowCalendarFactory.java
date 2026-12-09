package com.ercanbeyen.bankingapplication.factory;

import com.ercanbeyen.bankingapplication.entity.CashFlowCalendar;
import com.ercanbeyen.bankingapplication.util.UserUtil;

import java.util.ArrayList;
import java.util.List;

public class MockCashFlowCalendarFactory {
    private MockCashFlowCalendarFactory() {}

    public static List<CashFlowCalendar> generateMockCashFlowCalendars() {
        CashFlowCalendar cashFlowCalendar1 = new CashFlowCalendar();
        cashFlowCalendar1.setId(UserUtil.generateRandomUUID());
        cashFlowCalendar1.setCashFlows(new ArrayList<>());

        CashFlowCalendar cashFlowCalendar2 = new CashFlowCalendar();
        cashFlowCalendar2.setId(UserUtil.generateRandomUUID());
        cashFlowCalendar2.setCashFlows(new ArrayList<>());

        CashFlowCalendar cashFlowCalendar3 = new CashFlowCalendar();
        cashFlowCalendar3.setId(UserUtil.generateRandomUUID());
        cashFlowCalendar3.setCashFlows(new ArrayList<>());

        return List.of(cashFlowCalendar1, cashFlowCalendar2, cashFlowCalendar3);
    }
}
