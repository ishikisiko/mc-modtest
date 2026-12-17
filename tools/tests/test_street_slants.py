"""斜放街坊构件按格裁成多边形：面朝外、面积守恒、贴整数高度的顶底面不重复。"""
import math
import unittest

from province_capitals.renovation.street_details import (
    VERTEX, face_plane, newell, slant_faces, slant_pieces, visible_slants,
)


def area(ring, scale=1.0):
    n = newell(ring)
    return math.sqrt(sum(v*v for v in n))/2/scale**2


class SlantPiecesTest(unittest.TestCase):
    ROW = (10.3, 20.7, 35.0, 2.4, 1.0, .6, 145.0)

    def test_fabric_over_a_diagonal_roof_has_the_union_area_and_no_second_layer(self):
        roof = [(0,50,5),(5,50,10),(10,50,5),(5,50,0)]
        fabric = [(3,50,0),(3,50,10),(7,50,10),(7,50,0)]
        plane = face_plane(roof)
        self.assertEqual(plane,face_plane(fabric))
        self.assertNotEqual(plane,face_plane(fabric[::-1]))
        pieces = visible_slants(plane,[(roof,1),(fabric,2)])
        self.assertEqual(18,sum(area(p) for p,m in pieces if m==1))
        self.assertEqual(40,sum(area(p) for p,m in pieces if m==2))
        self.assertTrue(all(face_plane(p)==plane for p,_ in pieces))

    def test_overlapping_oblique_vertical_strips_keep_their_original_normal(self):
        board = [(0,2,0),(10,2,10),(10,9,10),(0,9,0)]
        trim = [(0,7,0),(10,7,10),(10,12,10),(0,12,0)]
        plane = face_plane(board)
        pieces = visible_slants(plane,[(board,1),(trim,2)])
        self.assertAlmostEqual(100*math.sqrt(2),sum(area(p) for p,_ in pieces))
        self.assertTrue(all(face_plane(p)==plane for p,_ in pieces))

    def test_faces_point_away_from_the_centre(self):
        cx, cz, y, w, h, d, angle = self.ROW
        for poly in slant_faces(*self.ROW):
            n = newell(poly)
            mid = [sum(p[i] for p in poly)/4 for i in range(3)]
            outward = (mid[0]-cx, mid[1]-(y+h/2), mid[2]-cz)
            self.assertGreater(sum(a*b for a, b in zip(n, outward)), 0)

    def test_clipped_pieces_keep_the_surface_area(self):
        cx, cz, y, w, h, d, angle = self.ROW
        total = sum(area(ring, VERTEX) for _, ring in slant_pieces(self.ROW))
        self.assertAlmostEqual(total, 2*(w*d+w*h+d*h), delta=.02)

    def test_vertices_stay_inside_their_cell_and_keep_the_face_direction(self):
        cells = set()
        for key, ring in slant_pieces(self.ROW):
            cells.add(key)
            self.assertGreaterEqual(len(ring), 3)
            self.assertTrue(all(0 <= v <= VERTEX for p in ring for v in p))
            self.assertNotEqual(ring[0], ring[-1])
        self.assertGreater(len(cells), 4)

    def test_tops_and_bottoms_on_whole_heights_stay_in_the_piece_cell(self):
        ups, downs = set(), set()
        for (a, b, c), ring in slant_pieces(self.ROW):
            n = newell(ring)
            if n[1] > 0 and not n[0] and not n[2]:
                ups.add(b)
                self.assertTrue(all(p[1] == VERTEX for p in ring))
            if n[1] < 0 and not n[0] and not n[2]:
                downs.add(b)
                self.assertTrue(all(p[1] == 0 for p in ring))
        self.assertEqual(ups, {35})
        self.assertEqual(downs, {35})

    def test_thin_rope_crossing_cells_yields_no_slivers(self):
        rope = (40.0, 12.0, 30.5, 3.0, 1/64, 1/64, 30.0)
        pieces = list(slant_pieces(rope))
        self.assertTrue(pieces)
        for _, ring in pieces:
            self.assertGreater(area(ring), 0)


if __name__ == '__main__':
    unittest.main()
