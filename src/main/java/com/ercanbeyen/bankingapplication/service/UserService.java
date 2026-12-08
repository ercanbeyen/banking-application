package com.ercanbeyen.bankingapplication.service;

import com.ercanbeyen.bankingapplication.dto.UserDto;
import com.ercanbeyen.bankingapplication.dto.option.UserFilteringOption;
import com.ercanbeyen.bankingapplication.entity.File;
import com.ercanbeyen.bankingapplication.entity.User;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface UserService<T extends UserDto, V extends UserFilteringOption> {
    List<T> getUsers(V filteringOption);
    T getUser(Integer id);
    T createUser(T request);
    T updateUser(Integer id, T request);
    void deleteUser(Integer id);
    void uploadProfilePhoto(Integer id, MultipartFile request);
    File downloadProfilePhoto(Integer id);
    void deleteProfilePhoto(Integer id);
    User findByEmail(String email);
}
