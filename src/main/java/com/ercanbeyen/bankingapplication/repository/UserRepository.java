package com.ercanbeyen.bankingapplication.repository;

import com.ercanbeyen.bankingapplication.entity.User;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository<T extends User> extends BaseRepository<T> {

}
