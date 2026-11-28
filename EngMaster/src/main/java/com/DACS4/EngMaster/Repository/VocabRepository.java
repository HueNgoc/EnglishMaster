package com.DACS4.EngMaster.Repository;

import com.DACS4.EngMaster.Models.Vocab;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VocabRepository extends MongoRepository<Vocab,Long>
        {
}
