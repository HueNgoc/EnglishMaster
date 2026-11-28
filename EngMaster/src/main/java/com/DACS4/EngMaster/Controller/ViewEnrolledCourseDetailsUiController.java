package com.DACS4.EngMaster.Controller;

import com.DACS4.EngMaster.Models.Course;
import com.DACS4.EngMaster.Models.Progress;
import com.DACS4.EngMaster.Models.Quizz;
import com.DACS4.EngMaster.Models.Session;
import com.DACS4.EngMaster.Models.Test;
import com.DACS4.EngMaster.Models.User;
import com.DACS4.EngMaster.Services.CoursePreviewService;
import com.DACS4.EngMaster.Services.CourseServiceImp;
import com.DACS4.EngMaster.Services.LessonAccess;
import com.DACS4.EngMaster.Services.ProgressServiceImp;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.springframework.data.mongodb.core.query.Criteria.where;
@Controller
public class ViewEnrolledCourseDetailsUiController {

    public final CourseServiceImp courseServiceImp;
    public final ProgressServiceImp progressServiceImp;
    private final MongoTemplate mongo;
    private final LessonAccess lessonAccess;
    private final CoursePreviewService previews;


    @Autowired
    public ViewEnrolledCourseDetailsUiController(CourseServiceImp courseServiceImp, ProgressServiceImp progressServiceImp,
                                                  MongoTemplate mongo, LessonAccess lessonAccess,
                                                  CoursePreviewService previews) {
        this.courseServiceImp = courseServiceImp;
        this.progressServiceImp = progressServiceImp;
        this.mongo = mongo;
        this.lessonAccess = lessonAccess;
        this.previews = previews;
    }

    @GetMapping("/MainUI/ViewEnrolledCourseDetails")
    public String learningPage(@RequestParam(required = false) Long courseId, HttpSession session, Model model,
                               HttpServletResponse response, RedirectAttributes redirect) {
        if (!(session.getAttribute("User") instanceof User user) || user.getId() == null) {
            return "redirect:/User/LogIn";
        }
        if (courseId == null) return "redirect:/MainUI/ViewEnrolledCourse";
        response.setHeader("Cache-Control", "no-store");
        Progress progress;
        try {
            progress = progressServiceImp.getProgress(user.getId(), courseId);
        } catch (NoSuchElementException missingEnrollment) {
            redirect.addAttribute("courseId", courseId);
            return "redirect:/MainUI/ViewCourseDetails";
        }
        var preview = previews.load(courseId);
        if (preview == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("user", user);
        model.addAttribute("course", preview.course());
        model.addAttribute("preview", preview);
        model.addAttribute("plan", previews.learningPlan(preview, progress));
        return "MainUI/ViewEnrolledCourseDetails";
    }

    @GetMapping("/LoadEnrolledCourseData/{courseId}")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> ViewEnrolledCourseDetails(@PathVariable Long courseId, HttpSession session) {
        if (!(session.getAttribute("User") instanceof User user) || user.getId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            Progress progress = progressServiceImp.getProgress(user.getId(), courseId);
            Course course = courseServiceImp.GetCourse(courseId);
            if (course == null) {
                return ResponseEntity.notFound().build();
            }
            session.setAttribute("Course", course);
            return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                    .body(Map.of("progress", progress, "course", course));
        } catch (java.util.NoSuchElementException missingEnrollment) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/MainUI/ViewSessionDetail")
    public String openViewSessionDetails(@RequestParam(required = false) Long courseId,
                                         @RequestParam(required = false) Long lessonId,
                                         Model model, HttpSession session) {
        if (!(session.getAttribute("User") instanceof User)) {
            return "redirect:/User/LogIn";
        }
        if (courseId != null || lessonId != null) {
            if (courseId == null || lessonId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            }
            lessonAccess.requireAccess(courseId, lessonId, session);
            Session lesson = mongo.findOne(Query.query(where("_id").is(lessonId).and("courseId").is(courseId)), Session.class);
            if (lesson == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            model.addAttribute("activeLesson", lesson);
            model.addAttribute("activeCourseId", courseId);
        }
        return "MainUI/ViewSessionDetail";
    }
    @PutMapping("/UpdateCourseSessionProgress/{courseId}/{sessionId}" )
    @ResponseBody
    public ResponseEntity<String> updateSessionProgress (@PathVariable Long courseId, @PathVariable Long sessionId , Model model, HttpSession session)
    {
        User user = (User) session.getAttribute("User");

       if (user == null || user.getId() == null) {
           return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
       }
       if( progressServiceImp.updateSessionProgress(courseId,user.getId(),sessionId)) {

           return ResponseEntity.ok("Progress updated successfully");
       }
       else {

           Map<String, String> errorResponse = new HashMap<>();
           errorResponse.put("error", "An unexpected error occurred");

           return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse.toString());

       }
    }

    @GetMapping("/MainUI/ViewTest")
    public String openViewTestDetails(@RequestParam(required = false) Long courseId,
                                      @RequestParam(required = false) Long testId,
                                      Model model, HttpSession session, HttpServletResponse response) {
        if (!(session.getAttribute("User") instanceof User user) || user.getId() == null) {
            return "redirect:/User/LogIn";
        }
        response.setHeader("Cache-Control", "no-store");
        if (courseId == null && testId == null) return "MainUI/ViewTest";
        if (courseId == null || testId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (!progressServiceImp.isEnrolled(courseId, user.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var testQuery = Query.query(where("_id").is(testId).and("courseId").is(courseId));
        testQuery.fields().include("testName");
        var test = mongo.findOne(testQuery, Test.class);
        if (test == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var questionQuery = Query.query(where("testId").is(testId)).with(Sort.by("num", "_id"));
        questionQuery.fields().include("title", "AnswerA", "AnswerB", "AnswerC", "AnswerD");
        var questions = mongo.find(questionQuery, Quizz.class).stream()
                .map(q -> new TestQuestion(q.getId(), q.getTitle(),
                        Arrays.asList(q.getAnswerA(), q.getAnswerB(), q.getAnswerC(), q.getAnswerD())))
                .toList();
        model.addAttribute("activeCourseId", courseId);
        model.addAttribute("activeTest", new LearnerTest(testId, test.getTestName(), questions));
        return "MainUI/ViewTest";
    }

    public record LearnerTest(Long id, String name, List<TestQuestion> questions) {}
    public record TestQuestion(Long id, String title, List<String> choices) {}

}
