<?php 
if (session_status() === PHP_SESSION_NONE) {
    session_start();
}
$isDarkMode = !empty($_SESSION['dark_mode']);
?>
<!DOCTYPE html>
<html lang="en" data-bs-theme="<?php echo $isDarkMode ? 'dark' : 'light'; ?>">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>CodeSnip Vault</title>
    <!-- Bootstrap CSS -->
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/css/bootstrap.min.css" rel="stylesheet">
    <!-- Custom CSS -->
    <link rel="stylesheet" href="/codesnip-vault/assets/css/style.css">
</head>
<body>

<!-- Navbar -->
<nav class="navbar navbar-expand-lg border-bottom sticky-top bg-body-tertiary">
    <div class="container">
        <a class="navbar-brand fw-bold" href="/codesnip-vault/">📦 CodeSnip Vault</a>
        <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNav">
            <span class="navbar-toggler-icon"></span>
        </button>
        <div class="collapse navbar-collapse" id="navbarNav">
            <ul class="navbar-nav ms-auto align-items-center">
                <!-- Dark Mode Toggle Button -->
                <li class="nav-item me-2">
                    <button class="btn btn-sm btn-outline-secondary rounded-pill px-3" id="themeToggleBtn" type="button" title="Toggle Theme">
                        <span id="themeIcon"><?php echo $isDarkMode ? '☀️ Light' : '🌙 Dark'; ?></span>
                    </button>
                </li>

                <?php if (isset($_SESSION['user_id'])): ?>
                    <?php if (($_SESSION['role'] ?? '') === 'admin'): ?>
                        <li class="nav-item">
                            <a class="nav-link text-warning fw-semibold" href="/codesnip-vault/public/admin.php">🛡️ Admin</a>
                        </li>
                    <?php endif; ?>
                    <li class="nav-item">
                        <a class="nav-link" href="/codesnip-vault/public/dashboard.php">Dashboard</a>
                    </li>
                    <li class="nav-item">
                        <a class="nav-link" href="/codesnip-vault/public/profile.php">Profile</a>
                    </li>
                    <li class="nav-item">
                        <a class="nav-link text-danger" href="/codesnip-vault/public/logout.php">Logout</a>
                    </li>
                <?php else: ?>
                    <li class="nav-item">
                        <a class="nav-link" href="/codesnip-vault/public/login.php">Login</a>
                    </li>
                    <li class="nav-item">
                        <a class="nav-link btn btn-primary text-white btn-sm ms-2 px-3" href="/codesnip-vault/public/signup.php">Signup</a>
                    </li>
                <?php endif; ?>
            </ul>
        </div>
    </div>
</nav>

<div class="container mt-4">
