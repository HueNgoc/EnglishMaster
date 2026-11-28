package com.DACS4.EngMaster.Services;

import com.DACS4.EngMaster.Repository.UserRepository;
import com.DACS4.EngMaster.Models.User;
import com.DACS4.EngMaster.Repository.MongoCascadeDelete;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Optional;  // Import Optional class
import java.util.List;


@Service
public class UserServiceImp implements UserService{


    private final MongoCascadeDelete cascadeDelete;
    private final UserRepository repo;

    @Autowired
    public UserServiceImp(UserRepository repo, MongoCascadeDelete cascadeDelete) {
        this.cascadeDelete = cascadeDelete;
        this.repo = repo;
    }
    @Override
    public boolean SaveUser(User user) {
        try {
            if (user.getRole() == null) user.setRole("learner");
            repo.save(user);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public User LogInUser( User User) {
        System.out.println("Try to login user: "+User);
        try {
            List<User> UserList = repo.findAll();
            for (User user : UserList) {

                System.out.println("found: "+user);


                if( user.getUserName().equals(User.getUserName()) && user.getPassWord().equals(User.getPassWord()))
                {
                    System.out.println("Same");

                    return user;

                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
        System.out.println("Pass");
        return null;

    }

    @Override
    public ArrayList<User> ViewUsers(User user) {
        System.out.println("Admin user : " + user);
        ArrayList<User> users = new ArrayList<>(repo.findAll());
        System.out.println("User List : " + users);

        Iterator<User> iterator = users.iterator();
        while (iterator.hasNext()) {
            User userfound = iterator.next();
            if (userfound.getId().equals(user.getId())) {
                iterator.remove(); // Safe removal
            }
        }

        return users;
    }


    @Override
    public Boolean DelUser(Long userId) {
        try {
            Optional<User> user = repo.findById(userId);
            if (user.isPresent()) {
                cascadeDelete.user(userId);
                return true;
            }
            return false;
        }catch (Exception e)
        {
            e.printStackTrace();
            return false;
        }
    }


}
