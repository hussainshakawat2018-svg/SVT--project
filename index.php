<?php
session_start();

// If user is already logged in, redirect them directly to the dashboard
if (isset($_SESSION['user_id'])) {
    header("Location: public/dashboard.php");
    exit;
}

require_once __DIR__ . '/includes/header.php';
?>

<div class="row align-items-center py-5 g-4">
    <div class="col-lg-6 text-center text-lg-start">
        <span class="gh-visibility-pill mb-3">Developer Snippet Library</span>
        <h1 class="display-5 fw-bold mb-3">Your personal vault for reusable code.</h1>
        <p class="lead text-secondary mb-4">
            Stop losing useful snippets across old projects, chats, and text files.
            Save, tag, filter, and share your own tested solutions in seconds.
        </p>
        <div class="d-grid gap-2 d-sm-flex justify-content-center justify-content-lg-start">
            <a href="public/signup.php" class="btn btn-primary px-4 py-2">Create free account</a>
            <a href="public/login.php" class="btn gh-btn px-4 py-2">Sign in</a>
        </div>
    </div>

    <div class="col-lg-6">
        <div class="gh-gist-card">
            <div class="gh-gist-header d-flex justify-content-between align-items-center flex-wrap gap-2">
                <div class="d-flex align-items-center gap-2">
                    <span class="gh-lang-dot lang-php"></span>
                    <span class="gh-gist-title">pdo-connection.php</span>
                    <span class="gh-visibility-pill">Private</span>
                </div>
                <div class="d-flex align-items-center gap-2">
                    <span class="gh-topic-pill">#database</span>
                    <span class="gh-topic-pill">#pdo</span>
                </div>
            </div>
            <div class="gh-gist-meta text-secondary small">
                Standard secure PDO setup with UTF-8 and exception mode.
            </div>
            <pre class="gh-code-pre"><code>&lt;?php
$pdo = new PDO($dsn, $user, $pass, [
    PDO::ATTR_ERRMODE            =&gt; PDO::ERRMODE_EXCEPTION,
    PDO::ATTR_DEFAULT_FETCH_MODE =&gt; PDO::FETCH_ASSOC,
]);</code></pre>
        </div>
    </div>
</div>

<div class="row g-3 py-4 border-top">
    <div class="col-md-4">
        <div class="card h-100 p-3">
            <div class="card-body">
                <h6 class="fw-semibold mb-2">🔒 Private by default</h6>
                <p class="text-secondary small mb-0">
                    Every snippet stays private to your vault unless you toggle on a revocable, read-only share link.
                </p>
            </div>
        </div>
    </div>
    <div class="col-md-4">
        <div class="card h-100 p-3">
            <div class="card-body">
                <h6 class="fw-semibold mb-2">⚡ Instant live search</h6>
                <p class="text-secondary small mb-0">
                    Search across titles, descriptions, and code bodies or filter by language and #tags with zero page reload.
                </p>
            </div>
        </div>
    </div>
    <div class="col-md-4">
        <div class="card h-100 p-3">
            <div class="card-body">
                <h6 class="fw-semibold mb-2">📋 One-click copy &amp; share</h6>
                <p class="text-secondary small mb-0">
                    Copy code directly to your clipboard or share a clean read-only snippet page with teammates.
                </p>
            </div>
        </div>
    </div>
</div>

<?php require_once __DIR__ . '/includes/footer.php'; ?>
