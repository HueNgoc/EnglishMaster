function loadLessonExercises(courseId, lessonId) {
    if (!courseId || !lessonId) {
        return;
    }
    const root = document.getElementById('listeningMaterial').dataset.courseRoot;
    const lessonUrl = root + '/' + encodeURIComponent(courseId) + '/lessons/' + encodeURIComponent(lessonId);
    return Promise.all(['listening', 'reading'].map(skill =>
        loadLessonExercise(document.getElementById(skill + 'Exercise'), lessonUrl + '/exercises/' + skill)));
}

async function loadLessonExercise(container, url) {
    try {
        const response = await fetch(url, { cache: 'no-store' });
        if (!response.ok) {
            throw new Error('Could not load lesson exercise');
        }
        const exercise = await response.json();
        if (!exercise.questions.length) {
            container.replaceChildren();
            return;
        }
        renderLessonExercise(container, url, exercise);
    } catch {
        const message = document.createElement('p');
        message.textContent = 'Không tải được câu hỏi. Hãy tải lại trang để thử lại.';
        container.replaceChildren(message);
    }
}

function renderLessonExercise(container, url, exercise) {
    container.closest('.lesson-material').hidden = false;
    const form = document.createElement('form');
    form.className = 'lesson-exercise';
    const title = document.createElement('h4');
    title.textContent = 'Câu hỏi trắc nghiệm';
    const score = document.createElement('p');
    score.setAttribute('role', 'status');
    if (exercise.latestScore) {
        score.textContent = 'Lần nộp gần nhất · ' + formatLessonScore(exercise.latestScore);
    }
    form.append(title, score);

    const feedback = new Map();
    exercise.questions.forEach((question, index) => {
        const group = document.createElement('fieldset');
        const legend = document.createElement('legend');
        legend.textContent = (index + 1) + '. ' + question.title;
        group.append(legend);
        question.options.forEach((option, optionIndex) => {
            const label = document.createElement('label');
            const input = document.createElement('input');
            input.type = 'radio';
            input.name = String(question.id);
            input.value = optionIndex;
            input.required = true;
            label.append(input, String.fromCharCode(65 + optionIndex) + '. ' + option);
            group.append(label);
        });
        const result = document.createElement('p');
        const solution = document.createElement('div');
        solution.className = 'lesson-exercise-solution';
        solution.hidden = true;
        feedback.set(String(question.id), { result, solution });
        group.addEventListener('change', () => {
            result.textContent = '';
            delete result.dataset.feedback;
            solution.hidden = true;
        });
        group.append(result, solution);
        form.append(group);
    });

    const submit = document.createElement('button');
    submit.type = 'submit';
    submit.className = 'header-btn';
    submit.textContent = 'Nộp bài';
    form.append(submit);
    container.replaceChildren(form);

    form.addEventListener('submit', async event => {
        event.preventDefault();
        const answers = Object.fromEntries([...new FormData(form)].map(([id, value]) => [id, Number(value)]));
        const revision = exercise.revision;
        submit.disabled = true;
        form.querySelectorAll('fieldset').forEach(group => group.disabled = true);
        score.textContent = 'Đang chấm bài…';
        try {
            const response = await fetch(url, {
                method: 'POST',
                headers: {'Content-Type': 'application/json'},
                body: JSON.stringify({ revision, answers })
            });
            if (response.status === 409) {
                await loadLessonExercise(container, url);
                const status = container.querySelector('[role="status"]');
                if (status) {
                    status.textContent = 'Câu hỏi vừa được cập nhật. Hãy làm lại theo nội dung mới.';
                }
                return;
            }
            if (!response.ok) {
                throw new Error('Grading failed');
            }
            const result = await response.json();
            score.textContent = formatLessonScore(result.score);
            for (const [id, correct] of Object.entries(result.feedback)) {
                const { result: status, solution } = feedback.get(id);
                status.textContent = correct ? 'Đúng' : 'Chưa đúng';
                status.dataset.feedback = correct ? 'correct' : 'incorrect';
                const answer = result.solutions?.[id];
                if (answer) {
                    const heading = document.createElement('strong');
                    heading.textContent = 'Đáp án đúng · ' + answer.option + '. ' + answer.answer;
                    solution.replaceChildren(heading);
                    if (answer.explanation) {
                        const explanation = document.createElement('p');
                        explanation.textContent = answer.explanation;
                        solution.append(explanation);
                    }
                    solution.hidden = false;
                }
            }
        } catch {
            score.textContent = 'Chưa chấm được bài. Hãy thử nộp lại.';
        } finally {
            submit.disabled = false;
            form.querySelectorAll('fieldset').forEach(group => group.disabled = false);
        }
    });
}

function formatLessonScore(score) {
    return score.correct + '/' + score.total + ' câu đúng (' + Math.round(100 * score.correct / score.total) + '%)';
}
