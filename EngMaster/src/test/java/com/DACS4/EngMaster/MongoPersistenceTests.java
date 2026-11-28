package com.DACS4.EngMaster;

import com.DACS4.EngMaster.Models.Course;
import com.DACS4.EngMaster.Models.CurrentTestDetails;
import com.DACS4.EngMaster.Models.LessonAudio;
import com.DACS4.EngMaster.Models.LessonQuestion;
import com.DACS4.EngMaster.Models.LessonScore;
import com.DACS4.EngMaster.Models.Quizz;
import com.DACS4.EngMaster.Models.Progress;
import com.DACS4.EngMaster.Models.Session;
import com.DACS4.EngMaster.Models.User;
import com.DACS4.EngMaster.Repository.CourseRepository;
import com.DACS4.EngMaster.Repository.MongoCascadeDelete;
import com.DACS4.EngMaster.Repository.ProgressRepository;
import com.DACS4.EngMaster.Repository.SessionRepository;
import com.DACS4.EngMaster.Repository.UserRepository;
import com.DACS4.EngMaster.Services.TeacherDashboardService;
import com.DACS4.EngMaster.Services.CourseCoverStorage;
import com.DACS4.EngMaster.Services.CourseResultsService;
import com.DACS4.EngMaster.Services.LearnerDashboardService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ENGMASTER_MONGO_TEST_URI", matches = ".+")
class MongoPersistenceTests {
    private static final String DATABASE = "engmaster_test_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> System.getenv("ENGMASTER_MONGO_TEST_URI"));
        registry.add("spring.data.mongodb.database", () -> DATABASE);
    }

    @Autowired private MongoTemplate mongo;
    @Autowired private UserRepository users;
    @Autowired private CourseRepository courses;
    @Autowired private SessionRepository sessions;
    @Autowired private ProgressRepository progressRepository;
    @Autowired private MongoCascadeDelete cascadeDelete;
    @Autowired private TeacherDashboardService dashboard;
    @Autowired private LearnerDashboardService learners;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @MockBean private CourseCoverStorage covers;

    @Test
    void learnerCanSubmitLecturerApplicationAndAdminCanReviewIt() throws Exception {
        try {
            var learner = new User();
            learner.setUserName("application-learner");
            learner.setRole("learner");
            learner.setEmail("learner@example.test");
            users.save(learner);
            var admin = new User();
            admin.setUserName("application-admin");
            admin.setRole("admin");
            users.save(admin);

            mvc.perform(get("/MainUI/FormLec")).andExpect(redirectedUrl("/User/LogIn"));
            mvc.perform(get("/MainUI/FormLec").sessionAttr("User", learner)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("/Img/lecturer-application.png")))
                    .andExpect(content().string(containsString("learner@example.test")));
            var invalid = new MockMultipartFile("cv", "resume.pdf", "application/pdf", new byte[]{1});
            mvc.perform(lecturerForm(invalid, learner)).andExpect(status().isBadRequest());
            var pdf = new MockMultipartFile("cv", "resume.pdf", "application/pdf", "%PDF-1.4\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            mvc.perform(lecturerForm(pdf, learner)).andExpect(status().isOk());
            mvc.perform(get("/GetRequest").sessionAttr("User", learner)).andExpect(status().isForbidden());
            mvc.perform(get("/GetRequest").sessionAttr("User", admin)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].specialization").value("IELTS"))
                    .andExpect(jsonPath("$[0].certifications").value("TESOL"))
                    .andExpect(jsonPath("$[0].cvFile").isNotEmpty());
        } finally {
            mongo.getDb().drop();
        }
    }

    private MockHttpServletRequestBuilder lecturerForm(MockMultipartFile cv, User learner) {
        return multipart("/BecomeLec").file(cv).sessionAttr("User", learner)
                .param("fullName", "Linh Nguyen").param("email", "learner@example.test").param("phone", "0901234567")
                .param("degree", "bachelor").param("experience", "2").param("coverLetter", "I teach English.")
                .param("specialization", "IELTS").param("certifications", "TESOL").param("confirmed", "true");
    }

    @Test
    void lecturerCanBuildAndEditAnOwnedCourseThroughTheStudio() throws Exception {
        String studio = "/MainUI/CourseStudio";
        try {
            User lecturer = new User();
            lecturer.setUserName("studio-owner");
            lecturer.setRole("lecturer");
            users.save(lecturer);
            User visitor = new User();
            visitor.setUserName("studio-visitor");
            visitor.setRole("lecturer");
            users.save(visitor);

            mvc.perform(get("/MainUI/MakeCourse").sessionAttr("User", lecturer)).andExpect(redirectedUrl(studio));
            mvc.perform(get("/MainUI/ManageCourse").sessionAttr("User", lecturer))
                    .andExpect(redirectedUrl(studio + "?tab=courses"));
            mvc.perform(get(studio)).andExpect(redirectedUrl("/User/LogIn"));
            mvc.perform(get(studio).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Tạo khóa học")));
            mvc.perform(get(studio).param("tab", "courses").sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Bạn chưa có khóa học nào.")));

            byte[] cover = {1, 2, 3};
            var uploadedCover = new CourseCoverStorage.Cover(
                    "https://res.cloudinary.com/demo/image/upload/first.jpg", "first");
            when(covers.upload(any())).thenReturn(uploadedCover);
            mvc.perform(multipart(studio)
                            .file(new org.springframework.mock.web.MockMultipartFile("courseImage", "cover.jpg", "image/jpeg", cover))
                            .sessionAttr("User", lecturer)
                            .param("courseName", "Business English").param("difficulty", "easy")
                            .param("level", "A1").param("description", "Essential phrases for work"))
                    .andExpect(status().is3xxRedirection());
            Course course = courses.findByCreatorId(lecturer.getId(), PageRequest.of(0, 1)).getContent().getFirst();
            assertThat(course.getImageAvatar()).isNull();
            assertThat(course.getCoverUrl()).isEqualTo(uploadedCover.url());
            String path = studio + "/" + course.getId();
            mvc.perform(get(path).sessionAttr("User", visitor)).andExpect(status().isNotFound());
            mvc.perform(post(path).param("action", "delete").sessionAttr("User", visitor)).andExpect(status().isNotFound());
            mvc.perform(get(path).param("tab", "listening").sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Tạo một bài học")));

            saveStudio(path, "lessons", lecturer, Map.of(
                    "sessionName", "At the office", "ordinalNumbers", "1", "description", "Meeting a colleague"));
            Session lesson = courses.findById(course.getId()).orElseThrow().getSession().getFirst();
            String lessonId = lesson.getId().toString();
            saveStudio(path, "listening", lecturer, Map.of("lessonId", lessonId,
                    "audioUrl", "https://example.org/lesson.mp3", "transcript", "Hello, how are you?"));
            saveStudio(path, "reading", lecturer, Map.of("lessonId", lessonId,
                    "passage", "This is our new office.", "readingPrompt", "Where are they?",
                    "readingTranslation", "Đây là văn phòng mới của chúng tôi."));
            saveStudio(path, "vocabulary", lecturer, Map.of("lessonId", lessonId,
                    "vocabulary", "office", "meaning", "văn phòng", "phonetic", "/ˈɑːfɪs/"));
            saveStudio(path, "grammar", lecturer, Map.of("lessonId", lessonId,
                    "grammarname", "Present simple", "formula", "Subject + verb", "example", "I work here."));
            saveStudio(path, "lessons", lecturer, Map.of("editId", lessonId,
                    "sessionName", "Around the office", "ordinalNumbers", "1", "description", "Meeting a colleague"));
            lesson = sessions.findById(lesson.getId()).orElseThrow();
            assertThat(lesson.getAudioUrl()).isEqualTo("https://example.org/lesson.mp3");
            assertThat(lesson.getPassage()).isEqualTo("This is our new office.");
            assertThat(lesson.getReadingTranslation()).isEqualTo("Đây là văn phòng mới của chúng tôi.");
            assertThat(lesson.getVocab().getFirst().getMeaning()).isEqualTo("văn phòng");
            assertThat(lesson.getGrammar().getFirst().getGrammarname()).isEqualTo("Present simple");
            mvc.perform(get(path).param("tab", "vocabulary").param("lessonId", lessonId).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("văn phòng")));
            mvc.perform(post(path).param("tab", "listening").param("lessonId", lessonId)
                            .param("audioUrl", "http://example.org/audio.mp3").sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("HTTPS hợp lệ")));
            mvc.perform(post(path).param("tab", "reading").param("lessonId", "999999")
                            .param("passage", "Other lesson").sessionAttr("User", lecturer))
                    .andExpect(status().isNotFound());

            byte[] wav = HexFormat.of().parseHex(
                    "524946462800000057415645666d74201000000001000100401f0000803e000002001000646174610400000000000000");
            MockMultipartFile audio = new MockMultipartFile("audioFile", "lesson.wav", "audio/wav", wav);
            String audioPath = "/MainUI/courses/" + course.getId() + "/lessons/" + lessonId + "/audio";
            mvc.perform(multipart(path).file(audio).param("tab", "listening").param("lessonId", lessonId)
                            .param("transcript", "Listen and repeat.").sessionAttr("User", lecturer))
                    .andExpect(status().is3xxRedirection());
            assertThat(sessions.findById(lesson.getId()).orElseThrow().isAudioUploaded()).isTrue();
            mvc.perform(get(path).param("tab", "listening").param("lessonId", lessonId).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Âm thanh đã lưu")));
            mvc.perform(get(audioPath).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().contentType("audio/wav"))
                    .andExpect(content().bytes(wav));
            mvc.perform(get(audioPath).header("Range", "bytes=0-3").sessionAttr("User", lecturer))
                    .andExpect(status().isPartialContent()).andExpect(header().string("Content-Range", "bytes 0-3/48"));
            mvc.perform(get(audioPath)).andExpect(status().isUnauthorized());
            mvc.perform(get(audioPath).sessionAttr("User", visitor)).andExpect(status().isNotFound());
            Progress enrollment = new Progress();
            enrollment.setCourse(course);
            enrollment.setUser(visitor);
            progressRepository.save(enrollment);
            mvc.perform(get(audioPath).sessionAttr("User", visitor)).andExpect(status().isOk());
            mvc.perform(get("/LoadEnrolledCourseData/" + course.getId()).sessionAttr("User", visitor))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.course.session[0].readingTranslation")
                            .value("Đây là văn phòng mới của chúng tôi."));

            String explanation = "Câu mở đầu cho biết họ đang ở văn phòng.";
            Map<String, String> questionForm = Map.of("lessonId", lessonId, "title", "Where are they?", "num", "1",
                    "answerA", "Office", "answerB", "Station", "answerC", "Hotel", "answerD", "School",
                    "correctAnswer", "A", "explanation", explanation);
            saveStudio(path, "listening_questions", lecturer, questionForm);
            saveStudio(path, "reading_questions", lecturer, questionForm);
            String exercises = "/MainUI/courses/" + course.getId() + "/lessons/" + lessonId + "/exercises/";
            mvc.perform(get(exercises + "listening")).andExpect(status().isUnauthorized());
            mvc.perform(get(exercises + "listening").sessionAttr("User", visitor))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.questions.length()").value(1))
                    .andExpect(jsonPath("$.questions[0].correctAnswer").doesNotExist())
                    .andExpect(jsonPath("$.questions[0].explanation").doesNotExist())
                    .andExpect(jsonPath("$.questions[0].options[0]").value("Office"));
            long questionId = gradeExercise(exercises + "listening", visitor, 0, 1, explanation);
            gradeExercise(exercises + "reading", visitor, 1, 0, explanation);
            mvc.perform(get(path).param("tab", "listening_questions").param("lessonId", lessonId)
                            .param("editId", Long.toString(questionId)).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString(explanation)));
            var updated = new java.util.HashMap<>(questionForm);
            updated.put("editId", Long.toString(questionId));
            updated.put("correctAnswer", "B");
            saveStudio(path, "listening_questions", lecturer, updated);
            mvc.perform(get(exercises + "listening").sessionAttr("User", visitor))
                    .andExpect(jsonPath("$.latestScore").doesNotExist());
            mvc.perform(multipart(path).file(new MockMultipartFile("audioFile", "invalid.wav", "audio/wav", new byte[]{1}))
                            .param("tab", "listening").param("lessonId", lessonId).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("OGG hoặc WebM hợp lệ")));
            mvc.perform(get(audioPath).sessionAttr("User", lecturer)).andExpect(content().bytes(wav));
            saveStudio(path, "listening", lecturer, Map.of("lessonId", lessonId, "removeAudio", "true"));
            mvc.perform(get(audioPath).sessionAttr("User", lecturer)).andExpect(status().isNotFound());
            assertThat(sessions.findById(lesson.getId()).orElseThrow().isAudioUploaded()).isFalse();
            mvc.perform(multipart(path).file(audio).param("tab", "listening").param("lessonId", lessonId)
                            .sessionAttr("User", lecturer)).andExpect(status().is3xxRedirection());

            saveStudio(path, "tests", lecturer, Map.of("testName", "Office quiz", "testNumber", "1"));
            var quiz = courses.findById(course.getId()).orElseThrow().getTests().getFirst();
            saveStudio(path, "questions", lecturer, Map.of("testId", quiz.getId().toString(), "title", "Which word fits?",
                    "num", "1", "answerA", "Office", "answerB", "Airport",
                    "answerC", "Apartment", "answerD", "School", "correctAnswer", "A"));
            mvc.perform(get(path).param("tab", "questions").param("testId", quiz.getId().toString())
                            .sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Đáp án đúng · Office")));
            User secondLearner = new User();
            secondLearner.setUserName("learner-two");
            secondLearner.setRole("learner");
            users.save(secondLearner);
            String study = "/MainUI/ViewEnrolledCourseDetails";
            String testPage = "/MainUI/ViewTest";
            String studyCourseId = course.getId().toString();
            String testId = quiz.getId().toString();
            mvc.perform(get(study).param("courseId", studyCourseId).sessionAttr("User", secondLearner))
                    .andExpect(redirectedUrl("/MainUI/ViewCourseDetails?courseId=" + studyCourseId));
            mvc.perform(get(testPage).param("courseId", studyCourseId).param("testId", testId)
                            .sessionAttr("User", secondLearner))
                    .andExpect(status().isNotFound());
            mvc.perform(get(testPage).param("courseId", studyCourseId).param("testId", testId)
                            .sessionAttr("User", visitor))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Which word fits?")))
                    .andExpect(content().string(containsString("\"choices\":[\"Office\",\"Airport\",\"Apartment\",\"School\"]")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("correctAnswer"))));
            String enrolledPage = "/LoadSelectedCourse/" + course.getId();
            mvc.perform(get(enrolledPage).sessionAttr("User", secondLearner))
                    .andExpect(header().string("X-Course-Enrolled", "false"))
                    .andExpect(jsonPath("$.progress").doesNotExist())
                    .andExpect(jsonPath("$.tests[0].quizz[0].correctAnswer").doesNotExist());
            for (int repeat = 0; repeat < 2; repeat++) {
                mvc.perform(post("/EnrollInCourse/" + course.getId()).sessionAttr("User", secondLearner))
                        .andExpect(jsonPath("$.Response").value("True"));
            }
            mvc.perform(get(enrolledPage).sessionAttr("User", secondLearner))
                    .andExpect(header().string("X-Course-Enrolled", "true"));
            submitCourseTest(course.getId(), quiz.getId(), quiz.getQuizz().getFirst(), visitor, 0, 1);
            saveStudio(path, "tests", lecturer, Map.of("testName", "Second quiz", "testNumber", "2"));
            var quizTwo = courses.findById(course.getId()).orElseThrow().getTests().getLast();
            saveStudio(path, "questions", lecturer, Map.of("testId", quizTwo.getId().toString(), "title", "Which word fits?",
                    "num", "1", "answerA", "Office", "answerB", "Airport",
                    "answerC", "Apartment", "answerD", "School", "correctAnswer", "A"));
            quizTwo = courses.findById(course.getId()).orElseThrow().getTests().getLast();
            submitCourseTest(course.getId(), quizTwo.getId(), quizTwo.getQuizz().getFirst(), visitor, 1, 0);
            var legacyProgress = progressRepository.findByUserIdAndCourseId(secondLearner.getId(), course.getId()).orElseThrow();
            CurrentTestDetails legacy = new CurrentTestDetails();
            legacy.setTestId(quiz.getId());
            legacy.setCurrentScore(1);
            legacyProgress.setCurrentTest(legacy);
            legacyProgress.setCompletedTestIds(List.of(quiz.getId()));
            progressRepository.save(legacyProgress);
            submitCourseTest(course.getId(), quizTwo.getId(), quizTwo.getQuizz().getFirst(), secondLearner, 1, 0);
            mvc.perform(put("/UpdateCourseSessionProgress/" + course.getId() + "/" + lessonId).sessionAttr("User", visitor))
                    .andExpect(status().isOk());
            mvc.perform(get(study).param("courseId", studyCourseId).sessionAttr("User", visitor))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("100%")))
                    .andExpect(content().string(containsString("Unit 1: Around the office")))
                    .andExpect(content().string(containsString("skill=listening")))
                    .andExpect(content().string(containsString("Office quiz")))
                    .andExpect(content().string(containsString("Đã hoàn thành khóa học")));
            mvc.perform(get(study).param("courseId", studyCourseId).sessionAttr("User", secondLearner))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("66%")))
                    .andExpect(content().string(containsString("Tiếp tục học")));
            var report = mvc.perform(get(path).param("tab", "results").param("assessment", "test-" + quiz.getId())
                            .sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("2 học viên đăng ký")))
                    .andExpect(content().string(containsString("100%")))
                    .andExpect(content().string(containsString("learner-two")))
                    .andExpect(content().string(containsString("Bài kiểm tra 2 · Second quiz")))
                    .andExpect(content().string(containsString("Unit 1 · Around the office · Đọc")))
                    .andReturn().getModelAndView();
            var results = (CourseResultsService.Overview) report.getModel().get("results");
            assertThat(results.ranking()).extracting(CourseResultsService.Rank::place).containsExactly(1, 1);
            assertThat(results.ranking()).extracting(CourseResultsService.Rank::percent).containsExactly(100.0, 100.0);
            assertThat(results.students()).extracting(CourseResultsService.Student::percent).containsExactly(66, 100);
            mvc.perform(get(path).param("tab", "results").param("assessment", "reading-" + lessonId)
                            .sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("0.0%")));
            mvc.perform(get(path).param("tab", "results").sessionAttr("User", secondLearner))
                    .andExpect(status().isForbidden());
            assertThat(progressRepository.findByUserIdAndCourseId(visitor.getId(), course.getId())
                    .orElseThrow().getTestResults()).containsKeys(quiz.getId().toString(), quizTwo.getId().toString());
            mvc.perform(get(studio).param("tab", "courses").sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("2 học viên")));
            mvc.perform(get(studio).param("tab", "courses").sessionAttr("User", visitor))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Bạn chưa có khóa học nào.")));

            var replacementCover = new CourseCoverStorage.Cover(
                    "https://res.cloudinary.com/demo/image/upload/replacement.jpg", "replacement");
            when(covers.upload(any())).thenReturn(replacementCover);
            mvc.perform(multipart(path).file(new MockMultipartFile("courseImage", "cover.jpg", "image/jpeg", cover))
                            .sessionAttr("User", lecturer).param("courseName", "Business English")
                            .param("difficulty", "easy").param("level", "A1").param("description", "Test description"))
                    .andExpect(status().is3xxRedirection());
            assertThat(courses.findById(course.getId()).orElseThrow().getCoverUrl()).isEqualTo(replacementCover.url());
            verify(covers).deleteAfterCommit(uploadedCover.publicId());

            long vocabId = lesson.getVocab().getFirst().getId();
            String deck = "/MainUI/FlashCard";
            String courseId = course.getId().toString();
            mvc.perform(get(deck).param("courseId", courseId).param("lessonId", lessonId))
                    .andExpect(redirectedUrl("/User/LogIn"));
            mvc.perform(get(deck).param("courseId", courseId).param("lessonId", lessonId).sessionAttr("User", visitor))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("văn phòng")))
                    .andExpect(content().string(containsString("1 thẻ")));
            mvc.perform(get(path).param("tab", "flashcards").param("lessonId", lessonId).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("office")));
            mvc.perform(get(path).param("tab", "flashcards").param("lessonId", lessonId)
                            .param("editId", Long.toString(vocabId)).sessionAttr("User", lecturer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Mặt sau")));
            saveStudio(path, "flashcards", lecturer, Map.of("lessonId", lessonId, "editId", Long.toString(vocabId),
                    "flashcardFront", "at the office", "flashcardBack", "tại văn phòng",
                    "flashcardExample", "We meet at the office."));
            mvc.perform(get(deck).param("courseId", courseId).param("lessonId", lessonId).sessionAttr("User", visitor))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("tại văn phòng")))
                    .andExpect(content().string(containsString("We meet at the office.")));
            mvc.perform(get("/MainUI/ViewSessionDetail").param("courseId", courseId).param("lessonId", lessonId)
                            .sessionAttr("User", visitor))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("activeLesson")))
                    .andExpect(content().string(containsString("Around the office")));
            saveStudio(path, "lessons", lecturer, Map.of(
                    "sessionName", "At the station", "ordinalNumbers", "2", "description", "Buy a ticket"));
            Long secondLesson = courses.findById(course.getId()).orElseThrow().getSession().getLast().getId();
            String secondLessonId = secondLesson.toString();
            saveStudio(path, "vocabulary", lecturer, Map.of("lessonId", secondLessonId, "vocabulary", "station",
                    "meaning", "nhà ga"));
            mvc.perform(get(deck).param("courseId", courseId).param("lessonId", secondLessonId).sessionAttr("User", visitor))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("nhà ga")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("tại văn phòng"))));
            mvc.perform(post(path).param("tab", "flashcards").param("lessonId", secondLessonId)
                            .param("editId", Long.toString(vocabId)).param("flashcardBack", "wrong unit")
                            .sessionAttr("User", lecturer)).andExpect(status().isNotFound());
            assertThat(sessions.findById(lesson.getId()).orElseThrow().getVocab().getFirst().getMeaning())
                    .isEqualTo("văn phòng");

            mvc.perform(post(path).param("action", "delete").sessionAttr("User", lecturer))
                    .andExpect(redirectedUrl(studio + "?tab=courses"));
            assertThat(courses.existsById(course.getId())).isFalse();
            assertThat(sessions.existsById(lesson.getId())).isFalse();
            assertThat(mongo.findById(lesson.getId(), LessonAudio.class)).isNull();
            assertThat(mongo.findAll(LessonQuestion.class)).isEmpty();
            assertThat(mongo.findAll(LessonScore.class)).isEmpty();
            verify(covers).deleteAfterCommit(replacementCover.publicId());
        } finally {
            mongo.getDb().drop();
        }
    }

    private void saveStudio(String path, String tab, User lecturer, Map<String, String> form) throws Exception {
        MockHttpServletRequestBuilder request = post(path).param("tab", tab).sessionAttr("User", lecturer);
        form.forEach(request::param);
        mvc.perform(request).andExpect(status().is3xxRedirection());
    }

    private long gradeExercise(String path, User user, int option, int expected, String explanation) throws Exception {
        var response = mvc.perform(get(path).sessionAttr("User", user)).andReturn().getResponse();
        var exercise = json.readTree(response.getContentAsByteArray());
        long id = exercise.path("questions").get(0).path("id").asLong();
        String version = exercise.path("revision").asText();
        String body = json.writeValueAsString(Map.of("revision", version, "answers", Map.of(id, option)));
        mvc.perform(post(path).contentType(APPLICATION_JSON).content(body).sessionAttr("User", user))
                .andExpect(status().isOk()).andExpect(jsonPath("$.score.correct").value(expected))
                .andExpect(jsonPath("$.score.total").value(1))
                .andExpect(jsonPath("$.solutions['" + id + "'].option").value("A"))
                .andExpect(jsonPath("$.solutions['" + id + "'].explanation").value(explanation));
        mvc.perform(get(path).sessionAttr("User", user))
                .andExpect(jsonPath("$.latestScore.correct").value(expected));
        return id;
    }

    private void submitCourseTest(Long courseId, Long testId, Quizz question, User learner,
                                  int option, int expected) throws Exception {
        String body = json.writeValueAsString(Map.of(question.getId(), option));
        mvc.perform(post("/MainUI/courses/" + courseId + "/tests/" + testId + "/submit")
                        .contentType(APPLICATION_JSON).content(body).sessionAttr("User", learner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correct").value(expected));
    }

    @Test
    void rendersExploreCoursesWithRealFiltersAndAccountScopedBookmarks() throws Exception {
        try {
            var viewer = new User();
            viewer.setUserName("catalog-learner");
            viewer.setRole("learner");
            users.save(viewer);
            var other = new User();
            other.setUserName("another-learner");
            other.setRole("learner");
            users.save(other);
            var intro = new Course();
            intro.setCourseName("Everyday English");
            intro.setLevel("A1");
            intro.setDifficulty("easy");
            intro.setAuthor("Alice");
            intro.setDescription("Practice English in a café.");
            intro.setImageAvatar(HexFormat.of().parseHex("89504e470d0a1a0a0000000d49484452"));
            courses.save(intro);
            var travel = new Course();
            travel.setCourseName("Travel English");
            travel.setLevel("B1");
            travel.setDifficulty("medium");
            travel.setAuthor("Ben");
            travel.setDescription("Directions and travel topics.");
            courses.save(travel);
            var lesson = new Session();
            lesson.setCourse(intro);
            lesson.setSessionName("First introductions");
            lesson.setOrdinalNumbers(1);
            sessions.save(lesson);
            mongo.getCollection("session").updateOne(new org.bson.Document("_id", lesson.getId()),
                    new org.bson.Document("$set", new org.bson.Document("transcript", "PRIVATE TRANSCRIPT")
                            .append("passage", "PRIVATE PASSAGE")));
            for (int repeat = 0; repeat < 2; repeat++) {
                var enrollment = new Progress();
                enrollment.setUser(viewer);
                enrollment.setCourse(intro);
                progressRepository.save(enrollment);
            }

            String page = "/MainUI/ViewCourse";
            mvc.perform(get(page)).andExpect(redirectedUrl("/User/LogIn"));
            mvc.perform(get(page).sessionAttr("User", viewer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Featured Course")))
                    .andExpect(content().string(containsString("1 Enrolled")))
                    .andExpect(content().string(containsString("1 Lesson")))
                    .andExpect(content().string(containsString("/MainUI/ViewCourseDetails?courseId=" + intro.getId())));
            mvc.perform(get(page).param("level", "B1").param("q", "ben").param("difficulty", "medium")
                            .sessionAttr("User", viewer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Travel English")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Everyday English"))));
            mvc.perform(get(page + "/" + intro.getId() + "/cover").sessionAttr("User", viewer))
                    .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
            mvc.perform(post(page + "/saved").param("courseId", intro.getId().toString()).param("save", "true")
                            .sessionAttr("User", viewer))
                    .andExpect(status().is3xxRedirection());
            mvc.perform(get(page).param("saved", "true").sessionAttr("User", viewer))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Everyday English")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Travel English"))));
            mvc.perform(get(page).param("saved", "true").sessionAttr("User", other))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Bookmark a course")));
            mvc.perform(post(page + "/saved").param("courseId", intro.getId().toString()).param("save", "false")
                            .param("saved", "true").sessionAttr("User", viewer))
                    .andExpect(status().is3xxRedirection());
            mvc.perform(get(page).param("saved", "true").sessionAttr("User", viewer))
                    .andExpect(content().string(containsString("Bookmark a course")));

            String preview = "/MainUI/ViewCourseDetails";
            String introId = intro.getId().toString();
            mvc.perform(get(preview).param("courseId", introId)).andExpect(redirectedUrl("/User/LogIn"));
            mvc.perform(get(preview).param("courseId", introId).sessionAttr("User", other))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Unit 1: First introductions")))
                    .andExpect(content().string(containsString("Tham gia khóa học")))
                    .andExpect(content().string(containsString("listening reading")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("PRIVATE PASSAGE"))));
            mvc.perform(post(preview + "/save").param("courseId", introId).param("save", "true").sessionAttr("User", other))
                    .andExpect(redirectedUrl(preview + "?courseId=" + introId));
            mvc.perform(get(preview).param("courseId", introId).sessionAttr("User", other))
                    .andExpect(content().string(containsString("Đã lưu khóa học")));
            mvc.perform(post(preview + "/enroll").param("courseId", introId).sessionAttr("User", other))
                    .andExpect(redirectedUrl("/MainUI/ViewEnrolledCourseDetails?courseId=" + introId));
            mvc.perform(get(preview).param("courseId", introId).sessionAttr("User", other))
                    .andExpect(content().string(containsString("Tiếp tục học")));
        } finally {
            mongo.getDb().drop();
        }
    }

    @Test
    void enrollmentStatusIsIndependentForLearners() throws Exception {
        try {
            var resolver = new org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver(
                    mongo.getConverter().getMappingContext());
            resolver.resolveIndexFor(Progress.class).forEach(mongo.indexOps(Progress.class)::ensureIndex);
            User first = new User();
            first.setUserName("first-learner");
            first.setRole("learner");
            users.save(first);
            User second = new User();
            second.setUserName("second-learner");
            second.setRole("learner");
            users.save(second);
            Course course = new Course();
            course.setCourseName("Shared course");
            course.setStatus(true);
            courses.save(course);
            String courseId = course.getId().toString();
            String preview = "/MainUI/ViewCourseDetails";
            String statusPath = "/LoadSelectedCourse/" + courseId;
            String studyPath = "/LoadEnrolledCourseData/" + courseId;
            mvc.perform(get(statusPath).sessionAttr("User", second))
                    .andExpect(header().string("X-Course-Enrolled", "false"))
                    .andExpect(jsonPath("$.status").value(false));
            mvc.perform(get(studyPath).sessionAttr("User", second)).andExpect(status().isNotFound());
            mvc.perform(get("/LoadEnrolledCourse").sessionAttr("User", second))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
            mvc.perform(post(preview + "/enroll").param("courseId", courseId).sessionAttr("User", first))
                    .andExpect(redirectedUrl("/MainUI/ViewEnrolledCourseDetails?courseId=" + courseId));
            mvc.perform(get(preview).param("courseId", courseId).sessionAttr("User", second))
                    .andExpect(content().string(containsString("Tham gia khóa học")));
            try (var pool = java.util.concurrent.Executors.newFixedThreadPool(6)) {
                var attempts = java.util.stream.IntStream.range(0, 6)
                        .mapToObj(index -> pool.submit(() -> mvc.perform(post("/EnrollInCourse/" + courseId)
                                        .sessionAttr("User", second))
                                .andExpect(jsonPath("$.Response").value("True")).andReturn()))
                        .toList();
                for (var attempt : attempts) attempt.get();
            }
            assertThat(mongo.getCollection("progress").countDocuments(new org.bson.Document("courseId", course.getId())))
                    .isEqualTo(2);
            mvc.perform(get(statusPath).sessionAttr("User", second)).andExpect(jsonPath("$.status").value(true));
            mvc.perform(get("/LoadEnrolledCourse").sessionAttr("User", first))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
            mvc.perform(get(statusPath).sessionAttr("User", first)).andExpect(jsonPath("$.status").value(true));
            mvc.perform(get(studyPath).sessionAttr("User", second)).andExpect(status().isOk());
            assertThat(courses.findById(course.getId())).isPresent();
        } finally {
            mongo.getDb().drop();
        }
    }

    @Test
    void dashboardShowsAllOwnedEnrollmentsAndProgressPerCourse() throws Exception {
        try {
            var now = new Date();
            var older = Date.from(now.toInstant().minus(90, java.time.temporal.ChronoUnit.DAYS));
            mongo.getCollection("course").insertMany(List.of(
                    new org.bson.Document("_id", 101L).append("creatorId", 1L).append("courseName", "English Basics").append("level", "A1"),
                    new org.bson.Document("_id", 102L).append("creatorId", 1L).append("courseName", "Travel English").append("level", "B1"),
                    new org.bson.Document("_id", 103L).append("creatorId", 2L).append("courseName", "Other lecturer")));
            mongo.getCollection("user").insertMany(List.of(
                    new org.bson.Document("_id", 11L).append("userName", "Linh"),
                    new org.bson.Document("_id", 12L).append("userName", "Minh")));
            mongo.getCollection("session").insertMany(List.of(
                    new org.bson.Document("_id", 201L).append("courseId", 101L),
                    new org.bson.Document("_id", 202L).append("courseId", 102L).append("sessionName", "Asking directions")));
            mongo.getCollection("test").insertOne(new org.bson.Document("_id", 301L).append("courseId", 102L).append("testName", "Travel quiz"));
            mongo.getCollection("progress").insertMany(List.of(
                    new org.bson.Document("userId", 11L).append("courseId", 101L).append("dateStarted", older),
                    new org.bson.Document("userId", 11L).append("courseId", 101L).append("dateStarted", older)
                            .append("completedSessionIds", List.of(201L)),
                    new org.bson.Document("userId", 11L).append("courseId", 102L).append("dateStarted", now)
                            .append("completedSessionIds", List.of(201L, 202L, 202L)),
                    new org.bson.Document("userId", 12L).append("courseId", 102L).append("dateStarted", older),
                    new org.bson.Document("userId", 11L).append("courseId", 103L).append("dateStarted", now)));

            var overview = dashboard.load(1L, true);
            assertThat(overview.studentCount()).isEqualTo(1);
            assertThat(overview.students()).extracting(TeacherDashboardService.Student::name).containsExactly("Linh", "Minh");
            var linh = overview.students().getFirst();
            assertThat(linh.courses()).extracting(TeacherDashboardService.StudentCourse::name)
                    .containsExactly("English Basics", "Travel English");
            assertThat(linh.courses()).extracting(TeacherDashboardService.StudentCourse::percent).containsExactly(100, 50);
            assertThat(overview.students().getLast().courses().getFirst().percent()).isZero();

            var learner = learners.load(11L);
            assertThat(learner.courseCount()).isEqualTo(3);
            assertThat(learner.completedLessons()).isEqualTo(2);
            assertThat(learner.completedTests()).isZero();
            assertThat(learner.completionRate()).isEqualTo(66);
            assertThat(learner.recent()).extracting(LearnerDashboardService.RecentCourse::name)
                    .containsExactly("Travel English", "Other lecturer", "English Basics");
            assertThat(learners.load(12L).completedLessons()).isZero();

            var first = users.findById(11L).orElseThrow();
            var second = users.findById(12L).orElseThrow();
            String page = "/MainUI/ViewEnrolledCourse";
            mvc.perform(get(page)).andExpect(redirectedUrl("/User/LogIn"));
            mvc.perform(get(page).sessionAttr("User", first)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("My Enrolled Courses")))
                    .andExpect(content().string(containsString("50%")))
                    .andExpect(content().string(containsString("Review Course")))
                    .andExpect(content().string(containsString("Travel quiz")))
                    .andExpect(content().string(containsString("courseId=102#study-tests")));
            mvc.perform(get(page).param("q", "english").param("level", "B1").param("status", "in-progress")
                            .sessionAttr("User", first))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("<h2>Travel English</h2>")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("<h2>English Basics</h2>"))));
            mvc.perform(get(page).sessionAttr("User", second)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Asking directions")))
                    .andExpect(content().string(containsString("lessonId=202")))
                    .andExpect(content().string(org.hamcrest.Matchers.not(containsString("English Basics"))));
            mvc.perform(post(page + "/saved").param("courseId", "101").param("save", "true").sessionAttr("User", second))
                    .andExpect(status().isNotFound());
            mvc.perform(post(page + "/saved").param("courseId", "102").param("save", "true").sessionAttr("User", second))
                    .andExpect(status().is3xxRedirection());
            mvc.perform(get(page).sessionAttr("User", second)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("aria-pressed=\"true\"")));
        } finally {
            mongo.getDb().drop();
        }
    }

    @Test
    void retainsNumericIdsReferencesAndLargeUploads() {
        try {
            User user = new User();
            user.setUserName("mongo-test");
            users.save(user);

            Course course = new Course();
            course.setCourseName("MongoDB");
            course.setDateCreated(new Date());
            course.setCreator(user);
            byte[] image = new byte[17 * 1024 * 1024];
            image[image.length - 1] = 42;
            course.setImageAvatar(image);
            courses.save(course);

            Session session = new Session();
            session.setCourse(course);
            sessions.save(session);

            Progress progress = new Progress();
            progress.setCourse(course);
            progress.setUser(user);
            progress.setDateStarted(new Date());
            progress.setCompletedSessionIds(List.of(session.getId()));
            progressRepository.save(progress);

            assertThat(user.getId()).isPositive();
            assertThat(courses.findByCreatorId(user.getId(), PageRequest.of(0, 10))).hasSize(1);
            Course loaded = courses.findById(course.getId()).orElseThrow();
            assertThat(loaded.getCreator().getId()).isEqualTo(user.getId());
            assertThat(loaded.getSession()).extracting(Session::getId).containsExactly(session.getId());
            assertThat(loaded.getImageAvatar()).containsExactly(image);
            assertThat(progressRepository.findByUserIdAndCourseId(user.getId(), course.getId()))
                    .isPresent();
            var overview = dashboard.load(user.getId(), true);
            assertThat(overview.courseCount()).isEqualTo(1);
            assertThat(overview.studentCount()).isEqualTo(1);
            assertThat(overview.lessonCount()).isEqualTo(1);
            assertThat(overview.completionRate()).isEqualTo(100);
            assertThat(overview.activity()).hasSize(2);
            assertThat(dashboard.load(user.getId() + 1, false).courseCount()).isZero();

            cascadeDelete.course(course.getId());
            assertThat(courses.existsById(course.getId())).isFalse();
            assertThat(sessions.existsById(session.getId())).isFalse();
            assertThat(progressRepository.existsById(progress.getId())).isFalse();
            assertThat(mongo.getCollection("fs.files").countDocuments()).isZero();
        } finally {
            mongo.getDb().drop();
        }
    }
}
