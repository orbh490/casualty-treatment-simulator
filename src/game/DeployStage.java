package game;

/**
 * שלבי בניית הזירה אחרי "התחל סימולציה", לפי הסדר. מסך הטעינה (DeployScreen)
 * מקבל כל שלב רגע לפני שהוא מתחיל, ואת READY בסוף. כל שלב רץ בפריים משלו,
 * כך שהמסך מספיק להתעדכן בין השלבים.
 */
public enum DeployStage {
	ARENA, CASUALTIES, KNOWLEDGE, ATMOSPHERE, HUD, CONTROLS, READY
}
