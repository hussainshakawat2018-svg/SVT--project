<?php
session_start();
header('Content-Type: application/json');

$data = json_decode(file_get_contents('php://input'), true);
$darkMode = isset($data['dark_mode']) ? (int)$data['dark_mode'] : 0;
$darkMode = ($darkMode === 1) ? 1 : 0;
$themeName = $darkMode ? 'dark' : 'light';

// Always sync session and cookie so every tab/window stays in the chosen theme
$_SESSION['dark_mode'] = $darkMode;
setcookie('codesnip_theme', $themeName, [
    'expires'  => time() + 31536000,
    'path'     => '/',
    'samesite' => 'Lax'
]);

if (!isset($_SESSION['user_id'])) {
    echo json_encode(['success' => true, 'is_guest' => true, 'dark_mode' => $darkMode]);
    exit;
}

require_once __DIR__ . '/../config/db.php';

$userId = $_SESSION['user_id'];

// Update database for logged-in user
$stmt = $pdo->prepare("UPDATE users SET dark_mode = ? WHERE id = ?");
$stmt->execute([$darkMode, $userId]);

echo json_encode(['success' => true, 'dark_mode' => $darkMode]);
