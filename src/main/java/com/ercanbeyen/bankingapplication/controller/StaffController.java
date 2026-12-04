package com.ercanbeyen.bankingapplication.controller;

import com.ercanbeyen.bankingapplication.dto.StaffDto;
import com.ercanbeyen.bankingapplication.dto.option.StaffFilteringOption;
import com.ercanbeyen.bankingapplication.service.StaffService;
import com.ercanbeyen.bankingapplication.service.UserCredentialsService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/staffs")
@SecurityRequirement(name = "Bearer Authentication")
public class StaffController extends UserController<StaffDto, StaffFilteringOption> {
    private final StaffService staffService;

    public StaffController(StaffService staffService, UserCredentialsService userCredentialsService) {
        super(staffService, userCredentialsService);
        this.staffService = staffService;
    }

    @PostAuthorize("hasRole('ADMIN')")
    @GetMapping
    @Override
    public ResponseEntity<List<StaffDto>> getUsers(StaffFilteringOption filteringOption) {
        return ResponseEntity.ok(staffService.getUsers(filteringOption));
    }

    @PostAuthorize("#staffId == authentication.principal.id")
    @GetMapping("/{id}")
    @Override
    public ResponseEntity<StaffDto> getUser(@PathVariable("id") @P("staffId") Integer id) {
        return ResponseEntity.ok(staffService.getUser(id));
    }

    @PreAuthorize("hasAuthority('MANAGE_ENTITY')")
    @PostMapping
    @Override
    public ResponseEntity<StaffDto> createUser(@RequestBody @Valid StaffDto request) {
        return ResponseEntity.ok(staffService.createUser(request));
    }

    @PreAuthorize("#staffId == authentication.principal.id")
    @PutMapping("/{id}")
    @Override
    public ResponseEntity<StaffDto> updateUser(@PathVariable("id") @P("staffId") Integer id, @RequestBody @Valid StaffDto request) {
        return ResponseEntity.ok(staffService.updateUser(id, request));
    }

    @PreAuthorize("hasAuthority('MANAGE_ENTITY')")
    @DeleteMapping("/{id}")
    @Override
    public ResponseEntity<Void> deleteUser(@PathVariable("id") Integer id) {
        staffService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
