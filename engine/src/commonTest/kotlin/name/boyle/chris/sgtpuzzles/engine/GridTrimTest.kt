package name.boyle.chris.sgtpuzzles.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class GridTrimTest {
    @Test
    fun largeHatGridKeepsTheOriginalFaceAndEdgeOrder() {
        // Even the retained dots would need about 24 MiB for a dense table of pairs.
        val grid = Grid.new(GridType.HATS, 24, 24, "6,0,1,12,1,5,0,P")
        assertEquals(2508, grid.dots.size)
        assertEquals(2895, grid.edges.size)
        assertEquals(388, grid.faces.size)

        // Loopy indexes clues by face and saved moves by edge.
        val face = grid.faces[194]
        assertEquals(
            listOf(1218, 1316, 1317, 1318, 1319, 1278, 1277, 1276, 1284, 1131, 1130, 1129, 1220, 1219),
            face.dots.map { it!!.index },
        )
        assertEquals(
            listOf(1509, 1510, 1511, 1512, 1513, 1465, 1464, 1473, 1472, 1293, 1292, 1399, 1398, 1397),
            face.edges.map { it!!.index },
        )
    }
}
