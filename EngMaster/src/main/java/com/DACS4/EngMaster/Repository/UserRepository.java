package com.DACS4.EngMaster.Repository;

import com.DACS4.EngMaster.Models.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository  extends MongoRepository<User,Long> {
    //Optional<User> findByUserNameAndPassWord(String userName, String passWord);
    User findByUserName(String userName);
}
