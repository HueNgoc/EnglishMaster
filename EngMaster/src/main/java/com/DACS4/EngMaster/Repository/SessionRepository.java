package com.DACS4.EngMaster.Repository;


import com.DACS4.EngMaster.Models.Session;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository

public interface SessionRepository extends MongoRepository<Session,Long> {
}
