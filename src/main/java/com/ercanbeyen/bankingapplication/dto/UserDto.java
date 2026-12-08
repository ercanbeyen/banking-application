package com.ercanbeyen.bankingapplication.dto;

import com.ercanbeyen.bankingapplication.annotation.PhoneNumberRequest;
import com.ercanbeyen.bankingapplication.constant.enums.Gender;
import com.ercanbeyen.bankingapplication.constant.message.ResponseMessage;
import com.ercanbeyen.bankingapplication.embeddable.Address;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Data
public sealed class UserDto extends BaseDto permits CustomerDto, StaffDto {
    @NotBlank(message = "Name should not be blank")
    @Size(min = 2, max = 100, message = "Length of name is not between {min} and {max}")
    String name;
    @NotBlank(message = "Surname should not be blank")
    @Size(min = 2, max = 100, message = "Length of surname is not between {min} and {max}")
    String surname;
    @NotBlank(message = "National identity should not be blank")
    @Pattern(regexp = "\\d{11}", message = "Length of national identity must be 11 characters")
    private String nationalId;
    @PhoneNumberRequest
    private String phoneNumber;
    private String jobTitle;
    @NotBlank(message = "Email should not be blank")
    @Email(message = ResponseMessage.INVALID_EMAIL)
    private String email;
    @NotNull(message = "Gender should not be null")
    private Gender gender;
    @NotNull(message = "Birth date should not be null")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate birthDate;
    private List<@Valid Address> addresses;

    public String getFullName() {
        return name + " " + surname;
    }
}
