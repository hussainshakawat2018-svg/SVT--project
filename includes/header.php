<?php 
if (session_status() === PHP_SESSION_NONE) {
    session_start();
}
if (isset($_SESSION['user_id'])) {
    $isDarkMode = !empty($_SESSION['dark_mode']);
} else {
    $isDarkMode = (($_COOKIE['codesnip_theme'] ?? '') === 'dark') || !empty($_SESSION['dark_mode']);
}
$currentPage = basename($_SERVER['PHP_SELF'] ?? '');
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

<!-- GitHub-style Header Bar -->
<nav class="navbar navbar-expand-lg gh-navbar sticky-top">
    <div class="container">
        <a class="navbar-brand d-flex align-items-center gap-2" href="/codesnip-vault/">
            <svg xmlns="http://www.w3.org/2000/svg" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <polyline points="16 18 22 12 16 6"></polyline>
                <polyline points="8 6 2 12 8 18"></polyline>
            </svg>
            <span>CodeSnip Vault</span>
        </a>
        <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNav">
            <span class="navbar-toggler-icon"></span>
        </button>
        <div class="collapse navbar-collapse" id="navbarNav">
            <ul class="navbar-nav ms-auto align-items-lg-center gap-1 mt-2 mt-lg-0">
                <!-- Dark Mode Toggle Button -->
                <li class="nav-item me-lg-2">
                    <button class="btn btn-sm gh-btn px-2" id="themeToggleBtn" type="button" title="Toggle Theme">
                        <span id="themeIcon"><?php echo $isDarkMode ? '☀️ Light' : '🌙 Dark'; ?></span>
                    </button>
                </li>

                <?php if (isset($_SESSION['user_id'])): ?>
                    <?php if (($_SESSION['role'] ?? '') === 'admin'): ?>
                        <li class="nav-item">
                            <a class="nav-link gh-nav-link <?php echo ($currentPage === 'admin.php') ? 'active' : ''; ?>" href="/codesnip-vault/public/admin.php">🛡️ Admin</a>
                        </li>
                    <?php endif; ?>
                    <li class="nav-item">
                        <a class="nav-link gh-nav-link <?php echo ($currentPage === 'dashboard.php') ? 'active' : ''; ?>" href="/codesnip-vault/public/dashboard.php">Snippets</a>
                    </li>
                    <li class="nav-item">
                        <a class="nav-link gh-nav-link <?php echo ($currentPage === 'snippet_form.php') ? 'active' : ''; ?>" href="/codesnip-vault/public/snippet_form.php">+ New</a>
                    </li>
                    <li class="nav-item">
                        <a class="nav-link gh-nav-link <?php echo ($currentPage === 'profile.php') ? 'active' : ''; ?>" href="/codesnip-vault/public/profile.php">Profile</a>
                    </li>
                    <li class="nav-item ms-lg-1">
                        <a class="nav-link gh-nav-link text-danger" href="/codesnip-vault/public/logout.php">Sign out</a>
                    </li>
                <?php else: ?>
                    <li class="nav-item">
                        <a class="nav-link gh-nav-link <?php echo ($currentPage === 'login.php') ? 'active' : ''; ?>" href="/codesnip-vault/public/login.php">Sign in</a>
                    </li>
                    <li class="nav-item ms-lg-1">
                        <a class="btn btn-primary btn-sm px-3" href="/codesnip-vault/public/signup.php">Sign up</a>
                    </li>
                <?php endif; ?>
            </ul>
        </div>
    </div>
</nav>

<main class="gh-main">
<div class="container mt-4">
