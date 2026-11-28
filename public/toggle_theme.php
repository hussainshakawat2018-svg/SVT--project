<?php
session_start();
header('Content-Type: application/json');

if (!isset($_SESSION['user_id'])) {
    // If guest, just return success so frontend can still toggle via localStorage
    echo json_encode(['success' => true, 'is_guest' => true]);
    exit;
}

require_once __DIR__ . '/../config/db.php';

$data = json_decode(file_get_contents('php://input'), true);
$darkMode = isset($data['dark_mode']) ? (int)$data['dark_mode'] : 0;
$darkMode = ($darkMode === 1) ? 1 : 0;

$userId = $_SESSION['user_id'];

// Update database
$stmt = $pdo->prepare("UPDATE users SET dark_mode = ? WHERE id = ?");
$stmt->execute([$darkMode, $userId]);

// Sync session
$_SESSION['dark_mode'] = $darkMode;

echo json_encode(['success' => true, 'dark_mode' => $darkMode]);
