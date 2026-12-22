package de.drehtuer.nextrss.domain.content

import de.drehtuer.nextrss.domain.content.ContentBlock.Image
import de.drehtuer.nextrss.domain.content.ContentBlock.Paragraph
import de.drehtuer.nextrss.domain.content.ContentBlock.Quote
import de.drehtuer.nextrss.domain.content.RichText.Style
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

/**
 * The blocks the entry view shows for real items of the user's feeds (resources/fixtures/README.adoc), so that the
 * parser is checked against the HTML the feeds actually send and not only against hand-written snippets.
 */
class FeedFixturesTest {
    private fun blocks(name: String) = FeedFixture.load(name).blocks()

    /** The kind of each block, in order, e.g. `[Paragraph, Image]`. */
    private fun kinds(blocks: List<ContentBlock>) = blocks.map { it::class.simpleName }

    private fun images(blocks: List<ContentBlock>): List<Image> = blocks.flatMap { block ->
        when (block) {
            is Image -> listOf(block)
            is Quote -> images(block.blocks)
            else -> emptyList()
        }
    }

    private fun links(block: ContentBlock) =
        (block as Paragraph).text.spans.mapNotNull { (it.style as? Style.Link)?.url }

    private fun text(block: ContentBlock) = (block as Paragraph).text.text

    @ParameterizedTest(name = "{0}")
    @MethodSource("fixtureNames")
    fun `every fixture parses without an exception and gives blocks`(name: String) {
        val fixture = FeedFixture.load(name)
        assertTrue(fixture.blocks().isNotEmpty(), "no blocks for $name")
    }

    @Test
    fun `the fixtures are found`() {
        assertTrue(FeedFixture.names().size >= MINIMUM_FIXTURES, FeedFixture.names().toString())
    }

    @Nested
    inner class PennyArcade {
        @Test
        fun `a comic item only carries its title, no image (the feed's content, not a parser fault)`() {
            assertEquals(listOf(Paragraph(RichText("New Comic: .MPREG"))), blocks("penny-arcade-comic-mpreg"))
        }

        @Test
        fun `a news post is text with links, entities decoded`() {
            val blocks = blocks("penny-arcade-news-mpreg")
            assertEquals(listOf("Paragraph"), kinds(blocks))
            assertTrue(text(blocks[0]).startsWith("I don't play Fortnite, I was out of there"), text(blocks[0]))
            assertEquals(
                listOf(
                    "https://www.penny-arcade.com/comic/2026/12/14",
                    "https://www.penny-arcade.com/comic/2008/02/27/the-alien-the-mutant-the-heretic",
                ),
                links(blocks[0]),
            )
        }

        @Test
        fun `an image URL with percent escapes is kept as it is`() {
            val blocks = blocks("penny-arcade-news-older-code")
            assertEquals(listOf("Paragraph", "Image"), kinds(blocks))
            assertEquals(
                listOf(Image("https://assets.penny-arcade.com/news/image%20%282%29.6YCwoFek.png", null, null)),
                images(blocks),
            )
        }

        @Test
        fun `an embedded video is dropped, the text around it stays`() {
            val blocks = blocks("penny-arcade-news-overpower-video")
            assertEquals(listOf("Paragraph", "Paragraph"), kinds(blocks))
            assertEquals(listOf("https://www.youtube.com/watch?v=2fj2DXsLdt8"), links(blocks[0]))
            assertEquals("(CW)TB", text(blocks[1]))
        }

        @Test
        fun `an embedded post becomes a quote with its byline`() {
            val blocks = blocks("penny-arcade-news-overreach")
            assertEquals(listOf("Paragraph", "Quote"), kinds(blocks))
            val quoted = (blocks[1] as Quote).blocks
            assertEquals(listOf("Paragraph", "Paragraph"), kinds(quoted))
            assertEquals("— Gabe (@cwgabriel.bsky.social) February 23, 2026 at 9:37 AM", text(quoted[1]))
        }

        @Test
        fun `a linked image in a news post is shown between the paragraphs`() {
            val blocks = blocks("penny-arcade-news-luddites-drop")
            assertEquals(listOf("Paragraph", "Image", "Paragraph", "Paragraph"), kinds(blocks))
            assertEquals(
                listOf(
                    Image(
                        "https://assets.penny-arcade.com/news/" +
                            "916966206_17998195749114978_5897384979646579086_n.uBFPIP3z.jpg",
                        null,
                        null,
                        link = "https://store.penny-arcade.com/collections/frontpage",
                    ),
                ),
                images(blocks),
            )
            assertEquals("A few other items you might like in the New and Featured section also.", text(blocks[2]))
        }
    }

    @Nested
    inner class Xkcd {
        @Test
        fun `a comic is one image whose title carries the joke`() {
            assertEquals(
                listOf(
                    Image(
                        "https://imgs.xkcd.com/comics/internet_friends.png",
                        alt = "Hello, internet friends.",
                        title = "Hello, internet friends.",
                    ),
                ),
                blocks("xkcd-internet-friends"),
            )
        }

        @Test
        fun `entities in the title are decoded`() {
            val image = blocks("xkcd-helicopter-tree-trimming").single() as Image
            assertEquals("https://imgs.xkcd.com/comics/helicopter_tree_trimming.png", image.url)
            assertTrue(image.title!!.startsWith("While 'laser eye surgery' was at one time"), image.title)
            assertEquals(image.title, image.alt)
        }

        @Test
        fun `a linked store image uses src, not the 2x srcset candidate`() {
            assertEquals(
                listOf(
                    Image(
                        "https://imgs.xkcd.com/store_news/news_back.png",
                        alt = "The xkcd store is back, with shirts, stickers, and posters for sale.",
                        title = "xkcd store news",
                        link = "https://store.xkcd.com/",
                    ),
                ),
                blocks("xkcd-store-news"),
            )
        }
    }

    @Nested
    inner class Oglaf {
        // The feed sends a title card and an archive banner; the comic itself is only on the page.
        @Test
        fun `an item is its title card and archive banner, whose alt text is the page URL`() {
            val page = "https://www.oglaf.com/tabletop/"
            assertEquals(
                listOf(
                    Image("https://media.oglaf.com/story/tttabletop.jpg", null, null, page),
                    Image("https://media.oglaf.com/archive/arc-tabletop.jpg", page, null, page),
                ),
                blocks("oglaf-tabletop"),
            )
        }

        @Test
        fun `another item has the same structure`() {
            val page = "https://www.oglaf.com/wizards-guild/"
            assertEquals(
                listOf(
                    Image("https://media.oglaf.com/story/ttannouncement-wizar4d.jpg", null, null, page),
                    Image("https://media.oglaf.com/archive/arc-announcement.jpg", page, null, page),
                ),
                blocks("oglaf-wizards-guild"),
            )
        }
    }

    @Nested
    inner class PerryBibleFellowship {
        @Test
        fun `a comic is an image with a description as alt and the file name as title, then the footer`() {
            val blocks = blocks("pbf-meow")
            assertEquals(listOf("Image", "Paragraph"), kinds(blocks))
            val image = blocks[0] as Image
            assertEquals("https://pbfcomics.com/wp-content/uploads/2026/11/PBF-Me_Ow-2.png", image.url)
            assertTrue(image.alt!!.startsWith("A sad cat moans and wails: “Me ow”"), image.alt)
            assertEquals("PBF-Me_Ow", image.title)
            assertEquals("The post MeOw appeared first on The Perry Bible Fellowship.", text(blocks[1]))
            assertEquals(listOf("https://pbfcomics.com/comics/2741-2/", "https://pbfcomics.com"), links(blocks[1]))
        }

        @Test
        fun `an empty alt attribute gives no alt text`() {
            assertEquals(
                Image(
                    "https://pbfcomics.com/wp-content/uploads/2025/12/PBF-Hand_and_Hand.png",
                    alt = null,
                    title = "PBF-Hand_and_Hand",
                ),
                blocks("pbf-hand-and-hand").first(),
            )
        }

        @Test
        fun `quotes in the alt text are decoded`() {
            val image = blocks("pbf-lored").first() as Image
            assertEquals("https://pbfcomics.com/wp-content/uploads/2026/10/PBF-Lored.png", image.url)
            assertTrue(image.alt!!.contains("that says \"DO NOT PASS\""), image.alt)
        }
    }

    @Nested
    inner class WorkChronicles {
        private val selfCritique = substack("w_1456,c_limit,f_auto")

        /** The enclosure: the original the body's image links to, without the width limit. */
        private val selfCritiqueOriginal = substack("f_auto")

        private fun substack(options: String) =
            "https://substackcdn.com/image/fetch/\$s_!0_2l!,$options,q_auto:good,fl_progressive:steep/" +
                "https%3A%2F%2Fsubstack-post-media.s3.amazonaws.com%2Fpublic%2Fimages%2F" +
                "2446343b-461f-4a14-ac17-2e3d73c5f9ed_4800x4800.png"

        @Test
        fun `a comic is shown once, although the enclosure is a differently sized copy of the body's image`() {
            val fixture = FeedFixture.load("work-chronicles-self-critique")
            assertEquals(selfCritiqueOriginal, fixture.enclosureLink)
            assertEquals(listOf(Image(selfCritique, null, null, selfCritiqueOriginal)), fixture.blocks())
        }

        @Test
        fun `an announcement keeps its text around the single image`() {
            val blocks = blocks("work-chronicles-calendar")
            assertEquals(listOf("Paragraph", "Paragraph", "Paragraph", "Image"), kinds(blocks).take(4))
            assertEquals(1, images(blocks).size)
            assertEquals("Hello everyone!", text(blocks[0]))
        }
    }

    @Nested
    inner class RealTimeRendering {
        @Test
        fun `a WordPress figure with srcset gives the src image`() {
            val blocks = blocks("real-time-rendering-edge-anniversary")
            assertEquals(listOf("Paragraph", "Paragraph", "Image"), kinds(blocks))
            assertEquals(
                Image(
                    "https://www.realtimerendering.com/blog/wp-content/uploads/2025/11/image.png",
                    null,
                    null,
                    link = "https://www.realtimerendering.com/blog/wp-content/uploads/2025/11/image.png",
                ),
                blocks[2],
            )
        }
    }

    companion object {
        private const val MINIMUM_FIXTURES = 17

        @JvmStatic
        fun fixtureNames(): List<String> = FeedFixture.names()
    }
}
