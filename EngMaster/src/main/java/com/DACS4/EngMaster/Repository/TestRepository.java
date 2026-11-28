package com.DACS4.EngMaster.Repository;

import com.DACS4.EngMaster.Models.Test;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TestRepository  extends MongoRepository<Test,Long> {
}
