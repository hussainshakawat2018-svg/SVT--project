<?php
session_start();

// Ensure user is logged in AND is an admin
if (!isset($_SESSION['user_id']) || ($_SESSION['role'] ?? '') !== 'admin') {
    header("Location: dashboard.php");
    exit;
}

require_once __DIR__ . '/../config/db.php';
require_once __DIR__ . '/../classes/Csrf.php';

$message = '';
$error = '';

// Handle Admin Snippet Moderation (Delete)
if ($_SERVER['REQUEST_METHOD'] === 'POST' && isset($_POST['action']) && $_POST['action'] === 'delete_public_snippet') {
    if (!Csrf::validate($_POST['csrf_token'] ?? '')) {
        $error = "Session expired or invalid CSRF token.";
    } else {
        $snippetId = (int)($_POST['snippet_id'] ?? 0);
        if ($snippetId > 0) {
            $delStmt = $pdo->prepare("DELETE FROM snippets WHERE id = ?");
            if ($delStmt->execute([$snippetId])) {
                $message = "Snippet #{$snippetId} removed by admin moderation.";
            } else {
                $error = "Failed to remove snippet.";
            }
        }
    }
}

// 1. Fetch System Statistics
$totalUsers = (int)$pdo->query("SELECT COUNT(*) FROM users")->fetchColumn();
$totalSnippets = (int)$pdo->query("SELECT COUNT(*) FROM snippets")->fetchColumn();
$publicSnippetsCount = (int)$pdo->query("SELECT COUNT(*) FROM snippets WHERE is_public = 1")->fetchColumn();
$newThisWeek = (int)$pdo->query("SELECT COUNT(*) FROM snippets WHERE created_at >= (NOW() - INTERVAL 7 DAY)")->fetchColumn();

// 2. Fetch all public snippets for content moderation
$publicSnippetsQuery = "
    SELECT s.id, s.title, s.language, s.share_token, s.created_at, u.username, u.email
    FROM snippets s
    JOIN users u ON s.user_id = u.id
    WHERE s.is_public = 1
    ORDER BY s.created_at DESC
";
$publicSnippets = $pdo->query($publicSnippetsQuery)->fetchAll();

require_once __DIR__ . '/../includes/header.php';
?>

<div class="py-4">
    <div class="d-flex justify-content-between align-items-center mb-4 flex-wrap gap-2">
        <div>
            <h2 class="fw-bold mb-0">🛡️ Admin Dashboard</h2>
            <p class="text-secondary mb-0">System analytics and public content moderation.</p>
        </div>
        <a href="dashboard.php" class="btn btn-outline-secondary btn-sm">← Back to My Snippets</a>
    </div>

    <?php if ($message): ?>
        <div class="alert alert-success alert-dismissible fade show" role="alert">
            <?php echo htmlspecialchars($message); ?>
            <button type="button" class="btn-close" data-bs-dismiss="alert"></button>
        </div>
    <?php endif; ?>

    <?php if ($error): ?>
        <div class="alert alert-danger alert-dismissible fade show" role="alert">
            <?php echo htmlspecialchars($error); ?>
            <button type="button" class="btn-close" data-bs-dismiss="alert"></button>
        </div>
    <?php endif; ?>

    <!-- Stat Cards -->
    <div class="row g-3 mb-5">
        <div class="col-sm-6 col-lg-3">
            <div class="card shadow-sm border-0 p-3 h-100 bg-body-tertiary">
                <div class="d-flex justify-content-between align-items-center">
                    <div>
                        <div class="text-secondary small fw-semibold text-uppercase">Total Users</div>
                        <h2 class="fw-bold text-primary mb-0"><?php echo $totalUsers; ?></h2>
                    </div>
                    <div class="display-6">👥</div>
                </div>
            </div>
        </div>
        <div class="col-sm-6 col-lg-3">
            <div class="card shadow-sm border-0 p-3 h-100 bg-body-tertiary">
                <div class="d-flex justify-content-between align-items-center">
                    <div>
                        <div class="text-secondary small fw-semibold text-uppercase">Total Snippets</div>
                        <h2 class="fw-bold text-success mb-0"><?php echo $totalSnippets; ?></h2>
                    </div>
                    <div class="display-6">📝</div>
                </div>
            </div>
        </div>
        <div class="col-sm-6 col-lg-3">
            <div class="card shadow-sm border-0 p-3 h-100 bg-body-tertiary">
                <div class="d-flex justify-content-between align-items-center">
                    <div>
                        <div class="text-secondary small fw-semibold text-uppercase">Public Shared</div>
                        <h2 class="fw-bold text-info mb-0"><?php echo $publicSnippetsCount; ?></h2>
                    </div>
                    <div class="display-6">🌐</div>
                </div>
            </div>
        </div>
        <div class="col-sm-6 col-lg-3">
            <div class="card shadow-sm border-0 p-3 h-100 bg-body-tertiary">
                <div class="d-flex justify-content-between align-items-center">
                    <div>
                        <div class="text-secondary small fw-semibold text-uppercase">New This Week</div>
                        <h2 class="fw-bold text-warning mb-0"><?php echo $newThisWeek; ?></h2>
                    </div>
                    <div class="display-6">⚡</div>
                </div>
            </div>
        </div>
    </div>

    <!-- Public Snippet Moderation Table -->
    <div class="card shadow-sm border-0 p-4">
        <h4 class="fw-bold mb-3">Public Snippet Moderation</h4>
        <p class="text-secondary small mb-3">Review all snippets currently set to public by users. You can inspect the public view or moderate inappropriate content.</p>

        <?php if (empty($publicSnippets)): ?>
            <div class="alert alert-light border text-center py-4 text-secondary mb-0">
                No public snippets currently shared on the platform.
            </div>
        <?php else: ?>
            <div class="table-responsive">
                <table class="table table-hover align-middle mb-0">
                    <thead class="table-light">
                        <tr>
                            <th>ID</th>
                            <th>Title</th>
                            <th>Author</th>
                            <th>Language</th>
                            <th>Created</th>
                            <th>Public Link</th>
                            <th class="text-end">Action</th>
                        </tr>
                    </thead>
                    <tbody>
                        <?php foreach ($publicSnippets as $ps): ?>
                            <tr>
                                <td><span class="text-secondary small">#<?php echo $ps['id']; ?></span></td>
                                <td><strong><?php echo htmlspecialchars($ps['title']); ?></strong></td>
                                <td>
                                    <?php echo htmlspecialchars($ps['username']); ?>
                                    <div class="text-secondary small"><?php echo htmlspecialchars($ps['email']); ?></div>
                                </td>
                                <td>
                                    <span class="badge bg-secondary"><?php echo htmlspecialchars(strtoupper($ps['language'])); ?></span>
                                </td>
                                <td>
                                    <span class="text-secondary small"><?php echo date('M d, Y', strtotime($ps['created_at'])); ?></span>
                                </td>
                                <td>
                                    <a href="share.php?token=<?php echo urlencode($ps['share_token']); ?>" target="_blank" class="btn btn-sm btn-outline-info">
                                        View ↗
                                    </a>
                                </td>
                                <td class="text-end">
                                    <form method="POST" action="" onsubmit="return confirm('Are you sure you want to delete this public snippet as an administrator?');" class="d-inline">
                                        <?php echo Csrf::field(); ?>
                                        <input type="hidden" name="action" value="delete_public_snippet">
                                        <input type="hidden" name="snippet_id" value="<?php echo $ps['id']; ?>">
                                        <button type="submit" class="btn btn-sm btn-outline-danger">
                                            Moderate Delete
                                        </button>
                                    </form>
                                </td>
                            </tr>
                        <?php endforeach; ?>
                    </tbody>
                </table>
            </div>
        <?php endif; ?>
    </div>
</div>

<?php require_once __DIR__ . '/../includes/footer.php'; ?>
