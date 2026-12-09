package com.ercanbeyen.bankingapplication.service.impl;

import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.dto.StaffDto;
import com.ercanbeyen.bankingapplication.dto.option.StaffFilteringOption;
import com.ercanbeyen.bankingapplication.entity.File;
import com.ercanbeyen.bankingapplication.entity.Staff;
import com.ercanbeyen.bankingapplication.entity.User;
import com.ercanbeyen.bankingapplication.exception.ResourceNotFoundException;
import com.ercanbeyen.bankingapplication.helper.UserHelper;
import com.ercanbeyen.bankingapplication.mapper.StaffMapper;
import com.ercanbeyen.bankingapplication.repository.StaffRepository;
import com.ercanbeyen.bankingapplication.service.StaffService;
import com.ercanbeyen.bankingapplication.util.LoggingUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaffServiceImpl implements StaffService {
    private final StaffRepository staffRepository;
    private final StaffMapper staffMapper;
    private final UserHelper userHelper;

    @Override
    public List<StaffDto> getUsers(StaffFilteringOption filteringOption) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Predicate<Staff> staffPredicate = staff -> {
            String title = filteringOption.getTitle();
            LocalDate birthDateOption = filteringOption.getBirthDate();
            LocalDate staffBirthDate = staff.getBirthDate();

            Boolean titleFilter = Optional.ofNullable(title).isEmpty() || filteringOption.getTitle().equals(staff.getTitle());
            Boolean birthDayFilter = Optional.ofNullable(birthDateOption).isEmpty() || birthDateOption.getMonth().equals(staffBirthDate.getMonth()) && birthDateOption.getDayOfMonth() == staffBirthDate.getDayOfMonth();
            Boolean createdAtFilter = Optional.ofNullable(filteringOption.getCreatedAt()).isEmpty() || filteringOption.getCreatedAt().isEqual(LocalDate.ofInstant(staff.getCreatedAt(), ZoneId.systemDefault()));

            return titleFilter && birthDayFilter && createdAtFilter;
        };

        return staffRepository.findAll()
                .stream()
                .filter(staffPredicate)
                .map(staffMapper::entityToDto)
                .toList();
    }

    @Override
    public StaffDto getUser(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return staffMapper.entityToDto(findById(id));
    }

    @Override
    public StaffDto createUser(StaffDto request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        userHelper.checkUniqueness(null, request);

        Staff staff = staffMapper.dtoToEntity(request);
        Staff savedStaff = staffRepository.save(staff);
        log.info(LogMessage.RESOURCE_CREATE_SUCCESS, Entity.STAFF.getValue(), savedStaff.getId());

        return staffMapper.entityToDto(savedStaff);
    }

    @Override
    public StaffDto updateUser(Integer id, StaffDto request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        Staff staff = findById(id);

        userHelper.checkUniqueness(staff, request);

        staff.setName(request.getName());
        staff.setSurname(request.getSurname());
        staff.setPhoneNumber(request.getPhoneNumber());
        staff.setEmail(request.getEmail());
        staff.setGender(request.getGender());
        staff.setBirthDate(request.getBirthDate());
        staff.setTitle(request.getJobTitle());
        staff.setAddresses(request.getAddresses());

        Staff savedStaff = staffRepository.save(staff);

        return staffMapper.entityToDto(savedStaff);
    }

    @Override
    public void deleteUser(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        staffRepository.delete(findById(id));
    }

    @Override
    public void uploadProfilePhoto(Integer id, MultipartFile request) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        userHelper.uploadProfilePhoto(findById(id), request);
    }

    @Override
    public File downloadProfilePhoto(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return userHelper.downloadProfilePhoto(findById(id));
    }

    @Override
    public void deleteProfilePhoto(Integer id) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        userHelper.deleteProfilePhoto(findById(id));
    }

    @Override
    public User findByEmail(String email) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return staffRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND,  Entity.STAFF.getValue())));
    }

    @Override
    public StaffDto getStaffByNationalId(String nationalId) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        String entity = Entity.STAFF.getValue();

        Staff staff = staffRepository.findByNationalId(nationalId)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, entity)));

        log.info(LogMessage.RESOURCE_FOUND, entity);

        return staffMapper.entityToDto(staff);
    }

    @Override
    public boolean existsByNationalId(String nationalId) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());
        return staffRepository.existsByNationalId(nationalId);
    }

    private Staff findById(Integer id) {
        return staffRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, Entity.STAFF.getValue())));
    }
}
