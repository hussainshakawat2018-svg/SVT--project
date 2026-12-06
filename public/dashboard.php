<?php
session_start();

// Ensure user is logged in
if (!isset($_SESSION['user_id'])) {
    header("Location: login.php");
    exit;
}

require_once __DIR__ . '/../config/db.php';
require_once __DIR__ . '/../classes/Snippet.php';

$snippetModel = new Snippet($pdo);
$userId = $_SESSION['user_id'];

// Get filter/search inputs
$page     = isset($_GET['page']) ? max(1, (int)$_GET['page']) : 1;
$search   = trim($_GET['search'] ?? '');
$language = trim($_GET['language'] ?? '');
$tag      = trim($_GET['tag'] ?? '');

$data = $snippetModel->getUserSnippets($userId, $page, 10, $search, $language, $tag);
$snippets   = $data['snippets'];
$totalPages = $data['totalPages'];
$totalCount = $data['total'];

// Get languages for dropdown filter
$availableLanguages = $snippetModel->getUserLanguages($userId);

require_once __DIR__ . '/../includes/header.php';
?>

<div class="d-flex justify-content-between align-items-center mb-3 pb-3 border-bottom flex-wrap gap-2">
    <div>
        <div class="d-flex align-items-center gap-2">
            <h2 class="h4 fw-semibold mb-0">My Snippets</h2>
            <span class="gh-visibility-pill"><?php echo $totalCount; ?></span>
        </div>
        <p class="text-secondary small mb-0 mt-1">Signed in as <strong>@<?php echo htmlspecialchars($_SESSION['username']); ?></strong></p>
    </div>
    <a href="snippet_form.php" class="btn btn-primary btn-sm px-3 py-1">
        + New snippet
    </a>
</div>

<?php if (!empty($tag)): ?>
    <div class="alert alert-info py-2 d-flex justify-content-between align-items-center mb-3">
        <span>Filtering by tag: <strong>#<?php echo htmlspecialchars($tag); ?></strong></span>
        <a href="dashboard.php" class="btn btn-sm gh-btn">Clear tag ✕</a>
    </div>
<?php endif; ?>

<!-- Search and Filter Bar -->
<div class="card mb-4 p-2 bg-body-tertiary">
    <form method="GET" action="dashboard.php" id="filterForm" class="row g-2 align-items-center">
        <div class="col-md-5">
            <div class="input-group input-group-sm">
                <span class="input-group-text" id="searchSpinner">🔍</span>
                <input type="text" id="liveSearchInput" name="search" class="form-control" placeholder="Find a snippet..." 
                       value="<?php echo htmlspecialchars($search); ?>" autocomplete="off">
            </div>
        </div>
        <div class="col-md-3">
            <select id="liveLanguageSelect" name="language" class="form-select form-select-sm">
                <option value="">Language: All</option>
                <?php foreach ($availableLanguages as $lang): ?>
                    <option value="<?php echo htmlspecialchars($lang); ?>" <?php echo ($language === $lang) ? 'selected' : ''; ?>>
                        <?php echo htmlspecialchars(ucfirst($lang)); ?>
                    </option>
                <?php endforeach; ?>
            </select>
        </div>
        <div class="col-md-2">
            <button type="submit" class="btn btn-sm gh-btn w-100">Filter</button>
        </div>
        <?php if (!empty($search) || !empty($language) || !empty($tag)): ?>
            <div class="col-md-2">
                <a href="dashboard.php" class="btn btn-sm gh-btn w-100">Reset</a>
            </div>
        <?php endif; ?>
    </form>
</div>

<div id="snippetFeedContainer">
<!-- Snippet Feed -->
<?php if (empty($snippets)): ?>
    <div class="text-center py-5 border rounded-2 bg-body-tertiary">
        <div class="fs-2 text-secondary mb-2">📄</div>
        <h5 class="fw-semibold">No snippets found</h5>
        <p class="text-secondary small mb-3">
            <?php if (!empty($search) || !empty($language) || !empty($tag)): ?>
                Try adjusting your search query or clearing active filters.
            <?php else: ?>
                Your vault is empty. Create your first code snippet to get started.
            <?php endif; ?>
        </p>
        <a href="snippet_form.php" class="btn btn-primary btn-sm px-3">New snippet</a>
    </div>
<?php else: ?>
    <div class="d-flex flex-column gap-3">
        <?php foreach ($snippets as $s): ?>
            <?php $langClass = 'lang-' . preg_replace('/[^a-z0-9]/', '', strtolower($s['language'])); ?>
            <div id="snippet-card-<?php echo $s['id']; ?>">
                <div class="gh-gist-card">
                    <!-- GitHub Gist Header Bar -->
                    <div class="gh-gist-header d-flex justify-content-between align-items-center flex-wrap gap-2">
                        <div class="d-flex align-items-center gap-2 flex-wrap">
                            <span class="gh-lang-label">
                                <span class="gh-lang-dot <?php echo htmlspecialchars($langClass); ?>"></span>
                                <?php echo htmlspecialchars(strtoupper($s['language'])); ?>
                            </span>
                            <span class="text-secondary">/</span>
                            <a href="snippet_form.php?id=<?php echo $s['id']; ?>" class="gh-gist-title text-decoration-none">
                                <?php echo htmlspecialchars($s['title']); ?>
                            </a>
                            <?php if ($s['is_public']): ?>
                                <span class="gh-visibility-pill is-public">Public</span>
                            <?php else: ?>
                                <span class="gh-visibility-pill">Private</span>
                            <?php endif; ?>
                        </div>

                        <div class="d-flex align-items-center gap-1 flex-wrap">
                            <span class="text-secondary small me-2"><?php echo date('M d, Y', strtotime($s['created_at'])); ?></span>
                            <button class="btn btn-sm gh-btn copy-btn" data-code="<?php echo htmlspecialchars($s['code']); ?>">Copy</button>
                            <a href="snippet_form.php?id=<?php echo $s['id']; ?>" class="btn btn-sm gh-btn">Edit</a>
                            <a href="toggle_share.php?id=<?php echo $s['id']; ?>" class="btn btn-sm gh-btn">
                                <?php echo $s['is_public'] ? '🔒 Unshare' : '🔗 Share'; ?>
                            </a>
                            <?php if ($s['is_public'] && !empty($s['share_token'])): ?>
                                <a href="share.php?token=<?php echo urlencode($s['share_token']); ?>" target="_blank" class="btn btn-sm gh-btn text-success">
                                    Link ↗
                                </a>
                            <?php endif; ?>
                            <button class="btn btn-sm btn-outline-danger delete-btn" data-id="<?php echo $s['id']; ?>">
                                Delete
                            </button>
                        </div>
                    </div>

                    <!-- Description & Topic Tags Row -->
                    <?php if (!empty($s['description']) || !empty($s['tag_names'])): ?>
                        <div class="gh-gist-meta d-flex justify-content-between align-items-center flex-wrap gap-2">
                            <?php if (!empty($s['description'])): ?>
                                <div class="text-secondary small"><?php echo nl2br(htmlspecialchars($s['description'])); ?></div>
                            <?php endif; ?>
                            <?php if (!empty($s['tag_names'])): ?>
                                <div class="d-flex align-items-center gap-1 flex-wrap">
                                    <?php foreach (explode(',', $s['tag_names']) as $t): ?>
                                        <a href="dashboard.php?tag=<?php echo urlencode(trim($t)); ?>" class="gh-topic-pill">
                                            #<?php echo htmlspecialchars(trim($t)); ?>
                                        </a>
                                    <?php endforeach; ?>
                                </div>
                            <?php endif; ?>
                        </div>
                    <?php endif; ?>

                    <!-- Code Block -->
                    <pre class="gh-code-pre"><code><?php echo htmlspecialchars($s['code']); ?></code></pre>
                </div>
            </div>
        <?php endforeach; ?>
    </div>

    <!-- Pagination -->
    <?php if ($totalPages > 1): ?>
        <nav class="mt-4">
            <ul class="pagination justify-content-center">
                <li class="page-item <?php echo ($page <= 1) ? 'disabled' : ''; ?>">
                    <a class="page-link" href="?page=<?php echo $page - 1; ?>&search=<?php echo urlencode($search); ?>&language=<?php echo urlencode($language); ?>&tag=<?php echo urlencode($tag); ?>">Previous</a>
                </li>
                <?php for ($i = 1; $i <= $totalPages; $i++): ?>
                    <li class="page-item <?php echo ($i === $page) ? 'active' : ''; ?>">
                        <a class="page-link" href="?page=<?php echo $i; ?>&search=<?php echo urlencode($search); ?>&language=<?php echo urlencode($language); ?>&tag=<?php echo urlencode($tag); ?>"><?php echo $i; ?></a>
                    </li>
                <?php endfor; ?>
                <li class="page-item <?php echo ($page >= $totalPages) ? 'disabled' : ''; ?>">
                    <a class="page-link" href="?page=<?php echo $page + 1; ?>&search=<?php echo urlencode($search); ?>&language=<?php echo urlencode($language); ?>&tag=<?php echo urlencode($tag); ?>">Next</a>
                </li>
            </ul>
        </nav>
    <?php endif; ?>
<?php endif; ?>
</div> <!-- /#snippetFeedContainer -->

<?php require_once __DIR__ . '/../includes/footer.php'; ?>
