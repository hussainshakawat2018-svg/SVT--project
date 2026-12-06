<?php
session_start();

require_once __DIR__ . '/../config/db.php';

$token = trim($_GET['token'] ?? '');
$snippet = null;

if (!empty($token)) {
    // Look up snippet by token and ensure it is currently marked public
    $sql = "SELECT s.*, u.username, GROUP_CONCAT(t.name SEPARATOR ',') as tag_names
            FROM snippets s
            JOIN users u ON s.user_id = u.id
            LEFT JOIN snippet_tags st ON s.id = st.snippet_id
            LEFT JOIN tags t ON st.tag_id = t.id
            WHERE s.share_token = ? AND s.is_public = 1
            GROUP BY s.id LIMIT 1";

    $stmt = $pdo->prepare($sql);
    $stmt->execute([$token]);
    $snippet = $stmt->fetch();
}

require_once __DIR__ . '/../includes/header.php';
?>

<div class="row justify-content-center py-4">
    <div class="col-lg-9">
        <?php if (!$snippet): ?>
            <div class="text-center py-5 border rounded-4 bg-body-tertiary shadow-sm p-4">
                <div class="display-3 text-secondary mb-3">🔒</div>
                <h3 class="fw-bold mb-2">Snippet Unavailable</h3>
                <p class="text-secondary mb-4">
                    This snippet does not exist, has been deleted, or the owner has turned off public sharing.
                </p>
                <a href="/codesnip-vault/" class="btn btn-primary">Go to Home</a>
            </div>
        <?php else: ?>
            <?php $langClass = 'lang-' . preg_replace('/[^a-z0-9]/', '', strtolower($snippet['language'])); ?>
            <div class="d-flex justify-content-between align-items-start mb-3 flex-wrap gap-2">
                <div>
                    <h2 class="h4 fw-semibold mb-1">
                        <span class="text-secondary fw-normal">@<?php echo htmlspecialchars($snippet['username']); ?> /</span>
                        <?php echo htmlspecialchars($snippet['title']); ?>
                    </h2>
                    <p class="text-secondary small mb-0">
                        Shared snippet &middot; Created on <?php echo date('M d, Y', strtotime($snippet['created_at'])); ?>
                    </p>
                </div>
                <a href="/codesnip-vault/" class="btn btn-sm gh-btn">CodeSnip Vault Home</a>
            </div>

            <div class="gh-gist-card mb-4">
                <div class="gh-gist-header d-flex justify-content-between align-items-center flex-wrap gap-2">
                    <div class="d-flex align-items-center gap-2 flex-wrap">
                        <span class="gh-lang-label">
                            <span class="gh-lang-dot <?php echo htmlspecialchars($langClass); ?>"></span>
                            <?php echo htmlspecialchars(strtoupper($snippet['language'])); ?>
                        </span>
                        <span class="gh-visibility-pill is-public">Public</span>
                        <?php if (!empty($snippet['tag_names'])): ?>
                            <?php foreach (explode(',', $snippet['tag_names']) as $tagName): ?>
                                <span class="gh-topic-pill">#<?php echo htmlspecialchars(trim($tagName)); ?></span>
                            <?php endforeach; ?>
                        <?php endif; ?>
                    </div>
                    <button class="btn btn-sm gh-btn copy-btn" data-code="<?php echo htmlspecialchars($snippet['code']); ?>">
                        Copy
                    </button>
                </div>

                <?php if (!empty($snippet['description'])): ?>
                    <div class="gh-gist-meta text-secondary small">
                        <?php echo nl2br(htmlspecialchars($snippet['description'])); ?>
                    </div>
                <?php endif; ?>

                <pre class="gh-code-pre gh-code-pre-tall"><code><?php echo htmlspecialchars($snippet['code']); ?></code></pre>
            </div>
        <?php endif; ?>
    </div>
</div>

<?php require_once __DIR__ . '/../includes/footer.php'; ?>
