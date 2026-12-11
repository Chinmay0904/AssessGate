package com.assessify.config;

import com.assessify.enums.QuizStatus;
import com.assessify.enums.Role;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import com.assessify.service.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Idempotent demo data: four faculty accounts, one demo student and four published engineering
 * examinations with ten verified multiple-choice questions each.
 *
 * <p>Every record is checked before it is written, so restarting the application never duplicates a row
 * and never fails. The seeder runs only in the {@code dev} profile, so a production deployment never
 * creates accounts with a well-known password. It reuses the normal repositories, so passwords are
 * BCrypt-hashed by the same encoder used at registration, and publishing goes through the same status
 * column the rest of the application reads.</p>
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "ASSESSIFY_SEED_DEMO_DATA", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private static final String TEACHER_PASSWORD = "Teacher@123";
    private static final String STUDENT_PASSWORD = "Student@123";
    private static final BigDecimal ONE_MARK = BigDecimal.ONE;

    private final AuthService authService;
    private final UserRepository userRepository;
    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;

    public DataSeeder(AuthService authService,
                      UserRepository userRepository,
                      QuizRepository quizRepository,
                      QuestionRepository questionRepository,
                      AnswerOptionRepository answerOptionRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
    }

    private record SeedQuestion(String text, List<String> options, int correctIndex) {
    }

    private record SeedQuiz(String title, String description, int durationMinutes, List<SeedQuestion> questions) {
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        long rajesh = ensureAccount("Dr. Rajesh Kulkarni", "rajesh.kulkarni@assessgate.edu",
                TEACHER_PASSWORD, Role.TEACHER);
        long sneha = ensureAccount("Prof. Sneha Deshmukh", "sneha.deshmukh@assessgate.edu",
                TEACHER_PASSWORD, Role.TEACHER);
        long vikram = ensureAccount("Dr. Vikram Joshi", "vikram.joshi@assessgate.edu",
                TEACHER_PASSWORD, Role.TEACHER);
        long ananya = ensureAccount("Prof. Ananya Nair", "ananya.nair@assessgate.edu",
                TEACHER_PASSWORD, Role.TEACHER);
        ensureAccount("Demo Student", "student.demo@assessgate.edu", STUDENT_PASSWORD, Role.STUDENT);

        ensureQuiz(rajesh, COMPUTER_ENGINEERING);
        ensureQuiz(sneha, INFORMATION_TECHNOLOGY);
        ensureQuiz(vikram, EXTC_ENGINEERING);
        ensureQuiz(ananya, AI_DATA_SCIENCE);
    }

    private long ensureAccount(String fullName, String email, String rawPassword, Role role) {
        return userRepository.findByEmail(email)
                .map(existing -> existing.id())
                .orElseGet(() -> {
                    var created = authService.createAccount(fullName, email, rawPassword, role);
                    log.info("Seeded {} account: {}", role, email);
                    return created.id();
                });
    }

    private void ensureQuiz(long teacherId, SeedQuiz quiz) {
        if (quizRepository.findIdByTeacherAndTitle(teacherId, quiz.title()).isPresent()) {
            return;
        }
        long quizId = quizRepository.insert(teacherId, quiz.title(), quiz.description(),
                quiz.durationMinutes(), 3);
        int position = 1;
        for (SeedQuestion question : quiz.questions()) {
            long questionId = questionRepository.insert(quizId, question.text(), position, ONE_MARK);
            for (int index = 0; index < question.options().size(); index++) {
                answerOptionRepository.insert(questionId, question.options().get(index), index + 1,
                        index == question.correctIndex());
            }
            position++;
        }
        quizRepository.updateStatus(quizId, QuizStatus.PUBLISHED);
        log.info("Seeded and published examination: {}", quiz.title());
    }

    private static final SeedQuiz COMPUTER_ENGINEERING = new SeedQuiz(
            "BE Computer Engineering: Operating Systems, DBMS & Algorithms",
            "Operating systems, database systems and algorithm analysis at BE level: scheduling and "
                    + "deadlocks, virtual memory and page replacement, B+ trees and ACID, TCP congestion "
                    + "control and time-space complexity.",
            25,
            List.of(
                    new SeedQuestion(
                            "The Banker's algorithm is used by an operating system to:",
                            List.of("Detect a deadlock after it has already occurred",
                                    "Avoid deadlock by granting a request only when the system stays in a safe state",
                                    "Recover from a deadlock by killing the lowest-priority process",
                                    "Schedule CPU time with a multilevel feedback queue"),
                            1),
                    new SeedQuestion(
                            "A counting semaphore is initialised to 3. Two P (wait) operations complete and no "
                                    + "V (signal) operation runs. What is the semaphore value now?",
                            List.of("0", "1", "2", "3"),
                            1),
                    new SeedQuestion(
                            "A process references pages in the order 7, 0, 1, 2, 0, 3, 0, 4 with three physical "
                                    + "frames. How many page faults occur under LRU replacement, starting with all "
                                    + "frames empty?",
                            List.of("4", "5", "6", "7"),
                            2),
                    new SeedQuestion(
                            "Thrashing in a virtual-memory system is best described as:",
                            List.of("Paging so heavily that almost no CPU time is left for useful work",
                                    "A page fault on every single instruction fetch",
                                    "The kernel swapping out an idle process",
                                    "A high TLB hit ratio that slows down address translation"),
                            0),
                    new SeedQuestion(
                            "Which statement about a B+ tree index is correct?",
                            List.of("Every node stores a record pointer, so a range scan must visit each level",
                                    "All records live in leaf nodes and the leaves are linked, so range scans are efficient",
                                    "It keeps the whole table in key order inside the root node",
                                    "It forbids duplicate keys, so no secondary index can use it"),
                            1),
                    new SeedQuestion(
                            "Which ACID property guarantees that a committed transaction survives a power failure "
                                    + "after its commit record reached the write-ahead log?",
                            List.of("Atomicity", "Consistency", "Isolation", "Durability"),
                            3),
                    new SeedQuestion(
                            "A database schedule is conflict-serializable if and only if:",
                            List.of("No transaction reads a value written by another transaction",
                                    "Its precedence (serialization) graph contains no cycle",
                                    "Every transaction uses strict two-phase locking",
                                    "It commits the same number of transactions as a serial schedule"),
                            1),
                    new SeedQuestion(
                            "During TCP slow start, how does the congestion window grow before it reaches ssthresh?",
                            List.of("Linearly, by one segment per round trip",
                                    "Exponentially, roughly doubling each round trip",
                                    "It stays constant until the first timeout",
                                    "It halves on every acknowledgement"),
                            1),
                    new SeedQuestion(
                            "Dijkstra's shortest-path algorithm with a binary heap has which worst-case running time "
                                    + "for a graph with V vertices and E edges?",
                            List.of("O(V^2)", "O(E log V)", "O((V + E) log V)", "O(V^3)"),
                            2),
                    new SeedQuestion(
                            "The standard dynamic-programming solution to the 0/1 knapsack problem with n items and "
                                    + "capacity W runs in:",
                            List.of("O(n)", "O(n log W)", "O(nW)", "O(2^W)"),
                            2)));

    private static final SeedQuiz INFORMATION_TECHNOLOGY = new SeedQuiz(
            "BE Information Technology: Cloud Computing, Web Security & Networks",
            "Cloud, web security and networks at BE level: REST and HTTP semantics, JWT and OAuth 2.0, "
                    + "CSRF and XSS, containers and Kubernetes, CAP and eventual consistency, DNS, TLS and "
                    + "load balancing.",
            25,
            List.of(
                    new SeedQuestion(
                            "Which HTTP method is idempotent by definition, so repeating the same request leaves the "
                                    + "resource in the same state?",
                            List.of("POST", "PUT", "PATCH", "CONNECT"),
                            1),
                    new SeedQuestion(
                            "A server answers with HTTP 403. What does the client learn?",
                            List.of("The credentials are missing or invalid",
                                    "The resource does not exist",
                                    "The request is authenticated but the action is not allowed",
                                    "The server met an internal error"),
                            2),
                    new SeedQuestion(
                            "Which statement about a signed JWT is correct?",
                            List.of("The payload is encrypted, so claims stay unreadable without the secret",
                                    "The payload is only Base64URL-encoded and readable; the signature gives integrity",
                                    "It is stored in the database, so logout needs no token blacklist",
                                    "The signature also hides the header from clients"),
                            1),
                    new SeedQuestion(
                            "A CSRF token on a state-changing form protects against:",
                            List.of("An attacker forcing a signed-in browser to submit a request the user never intended",
                                    "Cross-site scripting inside the application's own templates",
                                    "SQL injection through a search field",
                                    "Repeated password guessing"),
                            0),
                    new SeedQuestion(
                            "In the OAuth 2.0 authorization-code flow, where is the authorization code exchanged for "
                                    + "an access token?",
                            List.of("Inside the user's browser",
                                    "At the authorization server's token endpoint, using the client secret",
                                    "At any resource server that accepts the token",
                                    "Inside the ID token itself"),
                            1),
                    new SeedQuestion(
                            "Which statement about Docker containers is correct?",
                            List.of("Each container runs its own guest kernel, like a virtual machine",
                                    "Containers share the host kernel and isolate processes with namespaces and cgroups",
                                    "Containers cannot share a network",
                                    "A container image is a running process"),
                            1),
                    new SeedQuestion(
                            "In Kubernetes, which controller keeps the requested number of identical pod replicas "
                                    + "running?",
                            List.of("Service", "Ingress", "ReplicaSet", "ConfigMap"),
                            2),
                    new SeedQuestion(
                            "Under the CAP theorem, during a network partition an AP system will:",
                            List.of("Reject all writes so consistency is preserved",
                                    "Keep serving reads and may return stale data",
                                    "Guarantee linearizability across all nodes",
                                    "Give up partition tolerance"),
                            1),
                    new SeedQuestion(
                            "Which DNS record type maps a host name to an IPv4 address?",
                            List.of("CNAME", "MX", "A", "TXT"),
                            2),
                    new SeedQuestion(
                            "A layer-7 load balancer can route a request by:",
                            List.of("Source IP address and TCP port only",
                                    "The HTTP Host header or the URL path",
                                    "The Ethernet MAC address",
                                    "The TLS record header only"),
                            1)));

    private static final SeedQuiz EXTC_ENGINEERING = new SeedQuiz(
            "BE EXTC Engineering: Signals, Digital Communication & Embedded Systems",
            "Signals, digital communication and embedded systems at BE level: Nyquist sampling and "
                    + "aliasing, Fourier and z-transform properties, QAM and Shannon capacity, interrupts and "
                    + "DMA, and CMOS power.",
            30,
            List.of(
                    new SeedQuestion(
                            "A band-limited signal has no frequency component above 4 kHz. What is the minimum "
                                    + "sampling rate that still allows exact reconstruction?",
                            List.of("2 kHz", "4 kHz", "8 kHz", "16 kHz"),
                            2),
                    new SeedQuestion(
                            "To prevent aliasing before sampling, the system must:",
                            List.of("Amplify the analogue signal",
                                    "Apply a low-pass anti-aliasing filter below half the sampling rate",
                                    "Increase the quantisation levels",
                                    "Use a sample-and-hold circuit with a long aperture"),
                            1),
                    new SeedQuestion(
                            "By the time-shift property of the Fourier transform, delaying a signal by t0:",
                            List.of("Changes the magnitude spectrum and keeps the phase",
                                    "Keeps the magnitude spectrum unchanged and adds a linear phase term",
                                    "Doubles the bandwidth",
                                    "Halves the magnitude of every component"),
                            1),
                    new SeedQuestion(
                            "The region of convergence of the z-transform of the causal sequence a^n u[n] is:",
                            List.of("|z| < |a|", "|z| > |a|", "Every z except z = a", "|z| = 1 only"),
                            1),
                    new SeedQuestion(
                            "For the same bandwidth and symbol rate, QPSK transmits how many bits per symbol?",
                            List.of("1", "2", "4", "8"),
                            1),
                    new SeedQuestion(
                            "A channel has a 1 MHz bandwidth and a signal-to-noise ratio of 15 (linear). What is its "
                                    + "Shannon capacity?",
                            List.of("1 Mbps", "2 Mbps", "4 Mbps", "8 Mbps"),
                            2),
                    new SeedQuestion(
                            "A DMA controller is used to:",
                            List.of("Move data between memory and a peripheral without the CPU copying every byte",
                                    "Raise the CPU clock frequency",
                                    "Convert analogue signals into digital samples",
                                    "Store the interrupt vector table"),
                            0),
                    new SeedQuestion(
                            "When a peripheral raises an interrupt, the processor finds the service routine address by:",
                            List.of("Reading the current stack frame",
                                    "Using the interrupt vector table entry for that interrupt number",
                                    "Polling every device in turn",
                                    "Running a hard-coded jump in the main loop"),
                            1),
                    new SeedQuestion(
                            "Dynamic power dissipation in CMOS logic is proportional to:",
                            List.of("V x f", "C x V^2 x f", "C x V x f^2", "R x I"),
                            1),
                    new SeedQuestion(
                            "A signal sampled at exactly the Nyquist rate and then passed through an ideal "
                                    + "reconstruction filter gives:",
                            List.of("A signal with aliasing at the band edge",
                                    "The original band-limited signal exactly",
                                    "Twice the original bandwidth",
                                    "Only the even harmonics of the signal"),
                            1)));

    private static final SeedQuiz AI_DATA_SCIENCE = new SeedQuiz(
            "BE AI & Data Science: Machine Learning, Deep Learning & Statistical Inference",
            "Machine learning, deep learning and statistical inference at BE level: bias-variance, L1 and "
                    + "L2 regularisation, gradient descent and backpropagation, transformer attention cost, "
                    + "ROC-AUC against precision-recall, PCA and Bayes' theorem.",
            30,
            List.of(
                    new SeedQuestion(
                            "A model has very low training error but a much higher validation error. This shows:",
                            List.of("High bias", "High variance, that is overfitting",
                                    "Underfitting caused by too many features",
                                    "A data leak in the validation split"),
                            1),
                    new SeedQuestion(
                            "Which regulariser pushes many weights exactly to zero and therefore performs feature "
                                    + "selection?",
                            List.of("L2 (ridge)", "L1 (lasso)", "Dropout", "Batch normalisation"),
                            1),
                    new SeedQuestion(
                            "During gradient descent the training loss keeps increasing. The most likely cause is:",
                            List.of("The learning rate is too large",
                                    "The dataset is too large",
                                    "The model has too few parameters",
                                    "The batch size is too small"),
                            0),
                    new SeedQuestion(
                            "The vanishing-gradient problem in deep sigmoid networks occurs because:",
                            List.of("The sigmoid derivative is at most 0.25, so gradients shrink when multiplied through many layers",
                                    "The learning rate is always too small",
                                    "Batch normalisation removes the gradients",
                                    "The loss function is non-convex"),
                            0),
                    new SeedQuestion(
                            "Self-attention over n tokens of dimension d costs, in time complexity:",
                            List.of("O(n d)", "O(n^2 d)", "O(n log d)", "O(d^2 log n)"),
                            1),
                    new SeedQuestion(
                            "On a heavily imbalanced classification problem, which statement is correct?",
                            List.of("ROC-AUC is insensitive to class balance, so precision-recall AUC often describes performance better",
                                    "Accuracy is always the best metric",
                                    "AUC cannot be computed when classes are imbalanced",
                                    "Recall is always equal to precision"),
                            0),
                    new SeedQuestion(
                            "The first principal component in PCA is:",
                            List.of("The feature with the largest mean",
                                    "The direction that maximises the variance of the projected data",
                                    "The eigenvector with the smallest eigenvalue",
                                    "A random linear combination chosen by the solver"),
                            1),
                    new SeedQuestion(
                            "Bayes' theorem states that P(A | B) equals:",
                            List.of("P(A) x P(B)", "P(B | A) x P(A) / P(B)", "P(B | A) / P(A)",
                                    "P(A) + P(B) - P(A and B)"),
                            1),
                    new SeedQuestion(
                            "Recall for the positive class is defined as:",
                            List.of("TP / (TP + FP)", "TP / (TP + FN)", "TN / (TN + FP)",
                                    "(TP + TN) / total"),
                            1),
                    new SeedQuestion(
                            "In k-fold cross-validation:",
                            List.of("The model is trained k times and each fold serves once as the validation set",
                                    "One fold is always held out and never used",
                                    "k must equal the number of features",
                                    "It can only be used for regression"),
                            0)));
}
