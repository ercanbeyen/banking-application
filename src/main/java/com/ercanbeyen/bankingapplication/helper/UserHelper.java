package com.ercanbeyen.bankingapplication.helper;

import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.constant.message.LogMessage;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.dto.CustomerDto;
import com.ercanbeyen.bankingapplication.dto.StaffDto;
import com.ercanbeyen.bankingapplication.dto.UserDto;
import com.ercanbeyen.bankingapplication.dto.request.FileUploadRequest;
import com.ercanbeyen.bankingapplication.entity.Customer;
import com.ercanbeyen.bankingapplication.entity.File;
import com.ercanbeyen.bankingapplication.entity.Staff;
import com.ercanbeyen.bankingapplication.entity.User;
import com.ercanbeyen.bankingapplication.exception.ResourceConflictException;
import com.ercanbeyen.bankingapplication.exception.ResourceExpectationFailedException;
import com.ercanbeyen.bankingapplication.exception.ResourceNotFoundException;
import com.ercanbeyen.bankingapplication.repository.CustomerRepository;
import com.ercanbeyen.bankingapplication.repository.StaffRepository;
import com.ercanbeyen.bankingapplication.service.FileService;
import com.ercanbeyen.bankingapplication.util.FileUtil;
import com.ercanbeyen.bankingapplication.util.LoggingUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.javatuples.Triplet;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;
import java.util.function.Predicate;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserHelper {
    private final CustomerRepository customerRepository;
    private final StaffRepository staffRepository;
    private final FileService fileService;

    public void uploadProfilePhoto(User user, MultipartFile file) {
        log.info(LogMessage.ECHO, LoggingUtil.getCurrentClassName(), LoggingUtil.getCurrentMethodName());

        String fileName = user.getFullName() + " - Profile Photo";
        FileUploadRequest fileUploadRequest = FileUtil.createFileUploadRequest(file, fileName);

        fileService.saveFile(fileUploadRequest)
                .thenAccept(profilePhoto -> {
                    user.setProfilePhoto(profilePhoto);

                    if (user instanceof Customer customer) {
                        customerRepository.save(customer);
                    } else if (user instanceof Staff staff) {
                        staffRepository.save(staff);
                    }
                }) // Profile photo upload
                .exceptionally(exception -> {
                    log.error(LogMessage.FILE_UPLOAD_ERROR, exception.getMessage());
                    throw new ResourceExpectationFailedException(ResponseMessage.FILE_UPLOAD_ERROR);
                });
    }

    public File downloadProfilePhoto(User user) {
        return user.getProfilePhoto()
                .orElseThrow(() -> new ResourceNotFoundException(String.format(ResponseMessage.NOT_FOUND, Entity.FILE.getValue())));
    }

    public void deleteProfilePhoto(User user) {
        user.setProfilePhoto(null); // Profile photo deletion

        if (user instanceof Customer customer) {
            customerRepository.save(customer);
        } else if (user instanceof Staff staff) {
            staffRepository.save(staff);
        }
    }

    public void checkUniqueness(User userInDb, UserDto request) {
        String nationalId = request.getNationalId();
        Triplet<String, String, String> uniqueFields = new Triplet<>(nationalId, request.getPhoneNumber(), request.getEmail());
        Predicate<User> userPredicate = getUserPredicate(userInDb, uniqueFields);

        boolean userExists;
        Entity entity;

        if (request instanceof CustomerDto) {
            entity = Entity.CUSTOMER;
            boolean customerExists = customerRepository.findAll()
                    .stream()
                    .anyMatch(userPredicate);
            userExists = customerExists || staffRepository.existsByNationalId(nationalId);
        } else if (request instanceof StaffDto) {
            entity = Entity.STAFF;
            boolean staffExists = staffRepository.findAll()
                    .stream()
                    .anyMatch(userPredicate);
            userExists = staffExists || customerRepository.existsByNationalId(nationalId);
        } else {
            throw new ResourceConflictException("Invalid entity!");
        }

        if (userExists) {
            log.error(LogMessage.RESOURCE_NOT_UNIQUE, entity);
            throw new ResourceConflictException(String.format(ResponseMessage.ALREADY_EXISTS, entity.getValue()));
        }

        log.info(LogMessage.RESOURCE_UNIQUE, entity.getValue());
    }

    private static Predicate<User> getUserPredicate(User userInDb, Triplet<String, String, String> uniqueFields) {
        String nationalId = uniqueFields.getValue0();
        String phoneNumber = uniqueFields.getValue1();
        String email = uniqueFields.getValue2();

        Predicate<User> nationalIdPredicate = user -> user.getNationalId().equals(nationalId);
        Predicate<User> phoneNumberPredicate = user -> user.getPhoneNumber().equals(phoneNumber);
        Predicate<User> emailPredicate = user -> user.getEmail().equals(email);

        if (Optional.ofNullable(userInDb).isPresent()) { // Add related predicates for updateUser case
            Predicate<User> userInDbPredicate = _ -> !userInDb.getNationalId().equals(nationalId);
            nationalIdPredicate = userInDbPredicate.and(nationalIdPredicate);

            userInDbPredicate = _ -> !userInDb.getPhoneNumber().equals(phoneNumber);
            phoneNumberPredicate = userInDbPredicate.and(phoneNumberPredicate);

            userInDbPredicate = _ -> !userInDb.getEmail().equals(email);
            emailPredicate = userInDbPredicate.and(emailPredicate);
        }

        return nationalIdPredicate.or(phoneNumberPredicate).or(emailPredicate);
    }
}
