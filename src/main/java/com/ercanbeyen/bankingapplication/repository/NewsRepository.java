package com.ercanbeyen.bankingapplication.repository;

import com.ercanbeyen.bankingapplication.entity.News;
import org.springframework.stereotype.Repository;

@Repository
public interface NewsRepository<T extends News> extends BaseRepository<T> {

}
