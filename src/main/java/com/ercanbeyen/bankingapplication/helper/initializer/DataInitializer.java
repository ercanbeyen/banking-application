package com.ercanbeyen.bankingapplication.helper.initializer;

import com.ercanbeyen.bankingapplication.constant.enums.*;
import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.dto.StaffDto;
import com.ercanbeyen.bankingapplication.dto.request.CreateRoleRequest;
import com.ercanbeyen.bankingapplication.dto.request.RegistrationRequest;
import com.ercanbeyen.bankingapplication.entity.Permission;
import com.ercanbeyen.bankingapplication.security.config.SystemAdminProperties;
import com.ercanbeyen.bankingapplication.service.*;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer {
    private final SystemAdminProperties systemAdminProperties;
    private final RoleService roleService;
    private final PermissionService permissionService;
    private final AuthService authService;

    @PostConstruct
    public void initialize() {
        /* Avoid repeated creation processes */
        if (roleService.existsByName(ERole.ADMIN)) {
            log.warn("{}s and {}s have already been created!", Entity.ROLE.getValue(), Entity.PERMISSION.getValue());
            return;
        }

        createRolesAndPermissions();
        createSystemAdmin();
    }

    public void createRolesAndPermissions() {
        Permission manageEntityPermission = permissionService.createPermission(EPermission.MANAGE_ENTITY.toString());
        Permission approveBranchOrderPermission = permissionService.createPermission(EPermission.APPROVE_BRANCH_ORDER.toString());
        Permission writeDataPermission = permissionService.createPermission(EPermission.WRITE_DATA.toString());
        Permission readDataPermission = permissionService.createPermission(EPermission.READ_DATA.toString());

        roleService.createRole(new CreateRoleRequest(ERole.ADMIN, Set.of(manageEntityPermission, approveBranchOrderPermission, writeDataPermission, readDataPermission)));
        roleService.createRole(new CreateRoleRequest(ERole.MANAGER, Set.of(approveBranchOrderPermission, writeDataPermission, readDataPermission)));
        roleService.createRole(new CreateRoleRequest(ERole.TELLER, Set.of(writeDataPermission, readDataPermission)));
        roleService.createRole(new CreateRoleRequest(ERole.PERSONAL_BANKER, Set.of(readDataPermission)));
        roleService.createRole(new CreateRoleRequest(ERole.USER, Set.of()));

        log.warn("{}s and {}s are created!", Entity.ROLE.getValue(), Entity.PERMISSION.getValue());
    }

    private void createSystemAdmin() {
        StaffDto staffDto = new StaffDto();
        staffDto.setName("Admin");
        staffDto.setSurname("User");
        staffDto.setNationalId(systemAdminProperties.getUsername());
        staffDto.setPhoneNumber("+905809452510");
        staffDto.setEmail("admin@bank.com");
        staffDto.setJobTitle("System Administrator");
        staffDto.setGender(Gender.MALE);
        staffDto.setBirthDate(LocalDate.of(1980, Month.NOVEMBER, 10));
        staffDto.setAddresses(new ArrayList<>());

        RegistrationRequest request = new RegistrationRequest(
                staffDto,
                systemAdminProperties.getPassword(),
                Set.of(ERole.ADMIN.toString())
        );

        authService.registerUser(request, UserType.STAFF);
        log.warn(LogMessage.RESOURCE_CREATE_SUCCESS, Entity.STAFF.getValue(), staffDto.getName());
    }
}
