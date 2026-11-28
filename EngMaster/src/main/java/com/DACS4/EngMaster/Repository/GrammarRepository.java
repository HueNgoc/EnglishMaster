package com.DACS4.EngMaster.Repository;

import com.DACS4.EngMaster.Models.Grammar;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GrammarRepository extends MongoRepository<Grammar,Long> {
}
