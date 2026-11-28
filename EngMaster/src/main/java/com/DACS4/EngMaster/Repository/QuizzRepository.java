package com.DACS4.EngMaster.Repository;


import com.DACS4.EngMaster.Models.Quizz;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface QuizzRepository extends MongoRepository<Quizz,Long> {
}
