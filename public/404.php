<?php
http_response_code(404);
session_start();
require_once __DIR__ . '/../includes/header.php';
?>

<div class="row justify-content-center py-5">
    <div class="col-md-7 col-lg-6 text-center">
        <div class="card shadow-sm border-0 p-5 rounded-4 bg-body-tertiary">
            <div class="display-1 fw-bold text-primary mb-2">404</div>
            <h2 class="fw-bold mb-3">Page Not Found</h2>
            <p class="text-secondary mb-4">
                Oops! The page or code snippet you're looking for doesn't exist, has been removed, or the link is expired.
            </p>
            <div class="d-flex justify-content-center gap-2 flex-wrap">
                <a href="/codesnip-vault/" class="btn btn-outline-secondary px-4 py-2">
                    ← Go to Home
                </a>
                <?php if (isset($_SESSION['user_id'])): ?>
                    <a href="dashboard.php" class="btn btn-primary px-4 py-2">
                        My Dashboard
                    </a>
                <?php else: ?>
                    <a href="login.php" class="btn btn-primary px-4 py-2">
                        Log In
                    </a>
                <?php endif; ?>
            </div>
        </div>
    </div>
</div>

<?php require_once __DIR__ . '/../includes/footer.php'; ?>
