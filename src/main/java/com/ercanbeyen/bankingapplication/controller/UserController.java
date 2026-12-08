package com.ercanbeyen.bankingapplication.controller;

import com.ercanbeyen.bankingapplication.constant.enums.Entity;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.dto.UserDto;
import com.ercanbeyen.bankingapplication.dto.option.UserFilteringOption;
import com.ercanbeyen.bankingapplication.dto.response.MessageResponse;
import com.ercanbeyen.bankingapplication.entity.File;
import com.ercanbeyen.bankingapplication.entity.UserCredentials;
import com.ercanbeyen.bankingapplication.service.UserCredentialsService;
import com.ercanbeyen.bankingapplication.service.UserService;
import com.ercanbeyen.bankingapplication.util.PhotoUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.parameters.P;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Objects;

@RequiredArgsConstructor
public abstract class UserController<T extends UserDto, V extends UserFilteringOption> {
    private final UserService<T, V> userService;
    private final UserCredentialsService userCredentialsService;

    @GetMapping
    public ResponseEntity<List<T>> getUsers(V filteringOption) {
        return new ResponseEntity<>(userService.getUsers(filteringOption), HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<T> getUser(@PathVariable("id") Integer id) {
        return new ResponseEntity<>(userService.getUser(id), HttpStatus.OK);
    }

    @PostMapping
    public ResponseEntity<T> createUser(@RequestBody @Valid T request) {
        return new ResponseEntity<>(userService.createUser(request), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<T> updateUser(@PathVariable("id") Integer id, @RequestBody @Valid T request) {
        return new ResponseEntity<>(userService.updateUser(id, request), HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable("id") Integer id) {
        userService.deleteUser(id);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    @PostMapping(value = "/{id}/photo/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MessageResponse<String>> uploadProfilePhoto(@PathVariable("id") @P("userId") Integer id, @RequestParam("file") MultipartFile request, @AuthenticationPrincipal UserDetails userDetails) {
        checkId(id, userDetails);
        PhotoUtil.checkPhoto(request);
        userService.uploadProfilePhoto(id, request);
        MessageResponse<String> response = new MessageResponse<>(ResponseMessage.FILE_UPLOAD_APPROVAL);
        return ResponseEntity.accepted().body(response);
    }

    @GetMapping(value = "/{id}/photo/download", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<byte[]> downloadProfilePhoto(@PathVariable("id") @P("userId") Integer id, @AuthenticationPrincipal UserDetails userDetails) {
        checkId(id, userDetails);

        File file = userService.downloadProfilePhoto(id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.getType()));
        headers.setContentLength(file.getData().length);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(file.getName())
                .build());

        return ResponseEntity.ok()
                .headers(headers)
                .body(file.getData());
    }

    @DeleteMapping("/{id}/photo")
    public ResponseEntity<MessageResponse<String>> deleteProfilePhoto(@PathVariable("id") @P("userId") Integer id, @AuthenticationPrincipal UserDetails userDetails) {
        checkId(id, userDetails);
        userService.deleteProfilePhoto(id);
        MessageResponse<String> response = new MessageResponse<>(String.format(ResponseMessage.DELETE_SUCCESS, Entity.FILE.getValue()));
        return ResponseEntity.ok(response);
    }

    private void checkId(Integer id, UserDetails userDetails) {
        UserCredentials userCredentials = userCredentialsService.findByUsername(userDetails.getUsername());

        if (!Objects.equals(userCredentials.getUserId(), id)) {
            throw new AccessDeniedException(String.format(ResponseMessage.ACCESS_DENIED, ResponseMessage.RESOURCE_FORBIDDEN));
        }
    }
}
